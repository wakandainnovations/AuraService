package com.aura.service.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class AuraDataFillerWeeklyRunnerTest {

    private static final ZoneId ZONE = ZoneId.of("America/Los_Angeles");

    private AuraDataFillerWeeklyRunner runner() {
        AuraDataFillerWeeklyRunner r = new AuraDataFillerWeeklyRunner();
        r.setDay(DayOfWeek.TUESDAY);
        r.setTime(LocalTime.of(6, 0));
        return r;
    }

    private static ZonedDateTime at(String isoLocal) {
        return java.time.LocalDateTime.parse(isoLocal).atZone(ZONE);
    }

    @Test
    void nextRunIsTheComingTuesdayMorning() {
        // Saturday -> the Tuesday after
        assertThat(runner().nextRun(at("2026-11-28T17:45:00"))).isEqualTo(at("2026-12-01T06:00:00"));
    }

    @Test
    void nextRunIsLaterTheSameTuesdayWhenBeforeTheRunTime() {
        assertThat(runner().nextRun(at("2026-12-01T05:59:00"))).isEqualTo(at("2026-12-01T06:00:00"));
    }

    @Test
    void nextRunIsAWeekLaterOnceTuesdaysRunTimeHasPassed() {
        assertThat(runner().nextRun(at("2026-12-01T06:00:00"))).isEqualTo(at("2026-12-08T06:00:00"));
        assertThat(runner().nextRun(at("2026-12-01T09:30:00"))).isEqualTo(at("2026-12-08T06:00:00"));
    }

    @Test
    void runOnceStartsTheJarWithTheWeeklyCommandAndReturnsItsExitCode(@TempDir Path dir) throws Exception {
        Path jar = Files.createFile(dir.resolve("AuraDataFiller.jar"));
        Path args = dir.resolve("args.txt");
        // stands in for `java`: records its arguments, prints a line, exits 3
        Path fakeJava = dir.resolve("fake-java");
        Files.writeString(fakeJava, "#!/bin/sh\necho \"$@\" > '" + args + "'\necho done\nexit 3\n");
        assertThat(fakeJava.toFile().setExecutable(true)).isTrue();

        AuraDataFillerWeeklyRunner r = runner();
        r.setJarPath(jar.toString());
        r.setJavaBinary(fakeJava.toString());
        r.setTimeout(Duration.ofSeconds(30));

        assertThat(r.runOnce()).isEqualTo(3);
        assertThat(Files.readString(args).trim())
                .isEqualTo("-jar " + jar.toFile().getAbsolutePath() + " " + AuraDataFillerWeeklyRunner.COMMAND);
    }

    @Test
    void runOnceKillsARunThatOutlivesTheTimeout(@TempDir Path dir) throws Exception {
        Path jar = Files.createFile(dir.resolve("AuraDataFiller.jar"));
        Path fakeJava = dir.resolve("fake-java");
        Files.writeString(fakeJava, "#!/bin/sh\nsleep 30\n");
        assertThat(fakeJava.toFile().setExecutable(true)).isTrue();

        AuraDataFillerWeeklyRunner r = runner();
        r.setJarPath(jar.toString());
        r.setJavaBinary(fakeJava.toString());
        r.setTimeout(Duration.ofMillis(300));

        assertThat(r.runOnce()).isEqualTo(-1);
    }

    @Test
    void runOnceSkipsWhenTheJarIsMissing(@TempDir Path dir) throws Exception {
        AuraDataFillerWeeklyRunner r = runner();
        r.setJarPath(new File(dir.toFile(), "missing.jar").getPath());
        assertThat(r.runOnce()).isEqualTo(-1);
    }
}
