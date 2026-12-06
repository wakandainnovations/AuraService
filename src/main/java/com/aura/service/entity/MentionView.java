package com.aura.service.entity;

import com.aura.service.enums.Platform;
import com.aura.service.enums.ReviewAspectCategory;
import com.aura.service.enums.Sentiment;

import java.time.Instant;

/**
 * What a post exposes to code that only reads it: implemented by {@link Mention} (a live post, last 28
 * days, with its text) and {@link MentionRecord} (any post, live or archived, whose text and link are null
 * once it is archived). Aggregations that should span all time take this type.
 */
public interface MentionView {
    Long getId();
    Platform getPlatform();
    String getPostId();
    String getContent();
    String getAuthor();
    Instant getPostDate();
    Sentiment getSentiment();
    String getPermalink();
    Short getSentimentScore();
    ReviewAspectCategory getReviewAspectCategory();
}
