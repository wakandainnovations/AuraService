package com.aura.service.service;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Runs AuraDataFiller's weekly new-release job once a week, by default every Tuesday at 06:00: for
 * every movie on the platform released the previous week, AuraDataFiller adds it to
 * movies_data_collection and saves its Whistle rating (rating_10) and its buzz around release, read
 * from the Whistle site. See AuraDataFiller's WeeklyReleaseService.
 *
 * <p>A dedicated daemon thread ({@code aura-data-filler-weekly}) loops for the life of the app:
 * it sleeps until the next run time, starts the AuraDataFiller jar as a child process
 * ({@code java -jar <jar> --weekly-releases-once}), logs its output, and goes back to sleep. A failed or
 * timed-out run is logged and the loop carries on; AuraDataFiller retries movies it couldn't finish
 * on the following week's run.
 *
 * <p>Configuration ({@code aura-data-filler.weekly.*}): enabled, jar, java, day, time, zone, timeout.
 */
@Slf4j
@Component
public class AuraDataFillerWeeklyRunner {

    static final String THREAD_NAME = "aura-data-filler-weekly";
    static final String COMMAND = "--weekly-releases-once";

    @Value("${aura-data-filler.weekly.enabled:true}")
    private boolean enabled = true;

    /** The AuraDataFiller shaded jar (mvn package in the AuraDataFiller project). */
    @Value("${aura-data-filler.weekly.jar:}")
    private String jarPath = "";

    /** The java binary to run it with; blank = the JVM running AuraService. */
    @Value("${aura-data-filler.weekly.java:}")
    private String javaBinary = "";

    @Value("${aura-data-filler.weekly.day:TUESDAY}")
    private DayOfWeek day = DayOfWeek.TUESDAY;

    @Value("${aura-data-filler.weekly.time:06:00}")
    private LocalTime time = LocalTime.of(6, 0);

    /** Blank = the machine's time zone. */
    @Value("${aura-data-filler.weekly.zone:}")
    private String zone = "";

    /** How long one run may take before the child process is killed. */
    @Value("${aura-data-filler.weekly.timeout:PT2H}")
    private Duration timeout = Duration.ofHours(2);

    private Clock clock = Clock.systemDefaultZone();
    private volatile Thread worker;

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        if (!enabled) {
            log.info("AuraDataFiller weekly run disabled (aura-data-filler.weekly.enabled=false)");
            return;
        }
        if (jarPath == null || jarPath.isBlank()) {
            log.warn("AuraDataFiller weekly run not started: aura-data-filler.weekly.jar is not set");
            return;
        }
        Thread t = new Thread(this::loop, THREAD_NAME);
        t.setDaemon(true);
        worker = t;
        t.start();
    }

    @PreDestroy
    public void stop() {
        Thread t = worker;
        if (t != null) t.interrupt();
    }

    private void loop() {
        log.info("AuraDataFiller weekly run scheduled every {} at {} ({}), jar {}", day, time, zoneId(), jarPath);
        while (!Thread.currentThread().isInterrupted()) {
            ZonedDateTime next = nextRun(ZonedDateTime.now(clock.withZone(zoneId())));
            log.info("Next AuraDataFiller weekly run: {}", next);
            try {
                sleepUntil(next);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            try {
                runOnce();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                log.error("AuraDataFiller weekly run failed", e);
            }
        }
        log.info("AuraDataFiller weekly run thread stopped");
    }

    /** The first {@code day} at {@code time} strictly after {@code now}. */
    ZonedDateTime nextRun(ZonedDateTime now) {
        ZonedDateTime candidate = now.with(TemporalAdjusters.nextOrSame(day)).with(time).withSecond(0).withNano(0);
        if (!candidate.isAfter(now)) {
            candidate = now.with(TemporalAdjusters.next(day)).with(time).withSecond(0).withNano(0);
        }
        return candidate;
    }

    /**
     * Sleeps in short steps rather than one long sleep, so the run still happens on time after the
     * machine has been asleep (a single Thread.sleep doesn't count suspended time on every OS).
     */
    private void sleepUntil(ZonedDateTime target) throws InterruptedException {
        while (true) {
            long ms = Duration.between(ZonedDateTime.now(clock.withZone(zoneId())), target).toMillis();
            if (ms <= 0) return;
            Thread.sleep(Math.min(ms, TimeUnit.MINUTES.toMillis(5)));
        }
    }

    /** Runs the job now, in this thread, and returns the child's exit code. */
    public int runOnce() throws Exception {
        File jar = new File(jarPath);
        if (!jar.isFile()) {
            log.warn("AuraDataFiller weekly run skipped: jar not found at {}", jar.getAbsolutePath());
            return -1;
        }
        List<String> command = command(jar);
        log.info("AuraDataFiller weekly run starting: {}", String.join(" ", command));
        long started = System.nanoTime();

        Process process = new ProcessBuilder(command)
                .directory(jar.getAbsoluteFile().getParentFile())
                .redirectErrorStream(true)
                .start();
        process.getOutputStream().close();

        // Drain output on its own thread so a full pipe can't block the child, and so waitFor's
        // timeout still applies when the child goes quiet.
        Thread pump = new Thread(() -> {
            try (BufferedReader in = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = in.readLine()) != null) log.info("[AuraDataFiller] {}", line);
            } catch (Exception e) {
                log.debug("AuraDataFiller output closed: {}", e.getMessage());
            }
        }, THREAD_NAME + "-output");
        pump.setDaemon(true);
        pump.start();

        try {
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                log.error("AuraDataFiller weekly run still going after {} — killing it", timeout);
                process.destroyForcibly();
                return -1;
            }
        } catch (InterruptedException e) {
            process.destroy();
            throw e;
        }
        pump.join(TimeUnit.SECONDS.toMillis(10));
        int exit = process.exitValue();
        long secs = TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - started);
        if (exit == 0) log.info("AuraDataFiller weekly run finished in {}s", secs);
        else log.error("AuraDataFiller weekly run exited with code {} after {}s", exit, secs);
        return exit;
    }

    List<String> command(File jar) {
        String java = javaBinary == null || javaBinary.isBlank()
                ? Path.of(System.getProperty("java.home"), "bin", "java").toString()
                : javaBinary;
        List<String> cmd = new ArrayList<>();
        cmd.add(java);
        cmd.add("-jar");
        cmd.add(jar.getAbsolutePath());
        cmd.add(COMMAND);
        return cmd;
    }

    private ZoneId zoneId() {
        return zone == null || zone.isBlank() ? ZoneId.systemDefault() : ZoneId.of(zone.trim());
    }

    // ---- for tests ----

    void setDay(DayOfWeek day) { this.day = day; }
    void setTime(LocalTime time) { this.time = time; }
    void setJarPath(String jarPath) { this.jarPath = jarPath; }
    void setJavaBinary(String javaBinary) { this.javaBinary = javaBinary; }
    void setTimeout(Duration timeout) { this.timeout = timeout; }
}
