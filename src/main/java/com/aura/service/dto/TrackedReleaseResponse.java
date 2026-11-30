package com.aura.service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Admin view of one tracked release. {@code status} is derived from today (IST) vs the tracking
 * window: UPCOMING (window not started), TRACKING (being scanned now), ENDED, or EXCLUDED.
 * {@code collected} is the number of items stored so far per platform (x, instagram, reddit,
 * youtubeComments, youtubeVideos) - the proxy for how much collection budget a movie uses.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TrackedReleaseResponse {
    private Long id;
    private Integer tmdbId;
    private String entityName;
    private String title;
    private String originalTitle;
    private String language;
    private LocalDate releaseDate;
    private LocalDate trackFrom;
    private LocalDate trackUntil;
    private List<String> keywords;
    private String source;
    private Double popularity;
    private String posterUrl;
    private boolean excluded;
    private String excludedReason;
    private Instant excludedAt;
    private String status;
    /** 0-100 share of collected posts that look movie-related (null = not scored yet). */
    private Double relevancePct;
    private Integer relevanceSample;
    /** True once cleared for paid Instagram/Reddit scanning. */
    private boolean relevanceChecked;
    /** True when an admin restored the movie, exempting it from relevance auto-exclusion. */
    private boolean relevanceOverride;
    /**
     * True when the collector stopped tracking the movie because too few of its posts were about the
     * movie (relevance auto-exclusion): excluded, not restored, and relevancePct below
     * {@code tracked-releases.relevance.min-pct}. Public listings (the Whistle homepage and Race) hide
     * these; the film stays searchable.
     */
    private boolean lowRelevance;
    /** User-facing movie entities with this release's name (one per owner); empty = not on the platform. */
    private List<PlatformEntityRef> platformEntities;
    private Map<String, Long> collected;
    private long collectedTotal;
}
