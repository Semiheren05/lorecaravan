package com.semiheren.lorecaravan.build.internal.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A character build. References to other modules (game, patch, class, users) are plain ids. The score is changed
 * only by an atomic update query (see the repository), never through this entity.
 */
@Entity
@Table(name = "builds")
public class Build {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "game_id", nullable = false, updatable = false)
    private Long gameId;

    @Column(name = "author_id")
    private Long authorId;

    @Column(name = "patch_id", nullable = false)
    private Long patchId;

    @Column(name = "class_id", nullable = false)
    private Long classId;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(nullable = false, length = 140)
    private String slug;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private Playstyle playstyle;

    @Column(length = 300)
    private String summary;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private BuildContent content = BuildContent.empty();

    @Column(name = "description_md", nullable = false, columnDefinition = "text")
    private String descriptionMd = "";

    @Column(nullable = false, insertable = false, updatable = false)
    private int score;

    @Column(name = "marked_outdated", nullable = false)
    private boolean markedOutdated;

    @Column(name = "marked_outdated_by")
    private Long markedOutdatedBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ContentStatus status = ContentStatus.PUBLISHED;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Build() {
    }

    public Build(Long gameId, Long authorId) {
        this.gameId = gameId;
        this.authorId = authorId;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    /** Replaces everything the author can edit. */
    public void update(Long patchId, Long classId, String title, String slug, Playstyle playstyle, String summary,
            BuildContent content, String descriptionMd) {
        this.patchId = patchId;
        this.classId = classId;
        this.title = title;
        this.slug = slug;
        this.playstyle = playstyle;
        this.summary = summary;
        this.content = content;
        this.descriptionMd = descriptionMd;
    }

    public void markOutdated(Long userId) {
        this.markedOutdated = true;
        this.markedOutdatedBy = userId;
    }

    public void markCurrent() {
        this.markedOutdated = false;
        this.markedOutdatedBy = null;
    }

    public void delete() {
        this.status = ContentStatus.DELETED;
    }

    public Long getId() { return id; }
    public Long getGameId() { return gameId; }
    public Long getAuthorId() { return authorId; }
    public Long getPatchId() { return patchId; }
    public Long getClassId() { return classId; }
    public String getTitle() { return title; }
    public String getSlug() { return slug; }
    public Playstyle getPlaystyle() { return playstyle; }
    public String getSummary() { return summary; }
    public BuildContent getContent() { return content; }
    public String getDescriptionMd() { return descriptionMd; }
    public int getScore() { return score; }
    public boolean isMarkedOutdated() { return markedOutdated; }
    public Long getMarkedOutdatedBy() { return markedOutdatedBy; }
    public ContentStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
