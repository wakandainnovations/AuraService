package com.aura.service.entity;

import com.aura.service.enums.Platform;
import com.aura.service.enums.ReviewAspectCategory;
import com.aura.service.enums.Sentiment;
import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.hibernate.annotations.Immutable;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Read-only view of every post, live and archived: view {@code mentions_all} (the live {@code mentions}
 * plus {@code mentions_history}, which AuraDataCopierService's post retention fills with posts older than 28
 * days, without their text and links), linked to entities through {@code mention_entities_all}. Use it for
 * counts, trends and breakdowns that should cover all time; use {@link Mention} for anything that shows,
 * changes or replies to a post. {@link #getContent()} and {@link #getPermalink()} are null for archived posts.
 */
@Entity
@Immutable
@Table(name = "mentions_all")
@Data
@NoArgsConstructor
public class MentionRecord implements MentionView {

    @Id
    private Long id;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "mention_entities_all",
            joinColumns = @JoinColumn(name = "mention_id"),
            inverseJoinColumns = @JoinColumn(name = "managed_entity_id"),
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT),
            inverseForeignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Set<ManagedEntity> managedEntities = new LinkedHashSet<>();

    @Enumerated(EnumType.STRING)
    private Platform platform;

    private String postId;

    private String content;

    private String author;

    private Instant postDate;

    @Enumerated(EnumType.STRING)
    private Sentiment sentiment;

    private String permalink;

    @Column(name = "sentiment_score")
    private Short sentimentScore;

    @Enumerated(EnumType.STRING)
    @Column(name = "review_aspect_category")
    private ReviewAspectCategory reviewAspectCategory;
}
