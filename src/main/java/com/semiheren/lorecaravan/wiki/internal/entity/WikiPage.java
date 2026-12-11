package com.semiheren.lorecaravan.wiki.internal.entity;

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

/** A wiki page of a game. The game is referenced by id only (other module). The slug never changes. */
@Entity
@Table(name = "wiki_pages")
public class WikiPage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "game_id", nullable = false, updatable = false)
    private Long gameId;

    @Column(nullable = false, updatable = false, length = 140)
    private String slug;

    @Column(nullable = false, length = 160)
    private String title;

    @Column(name = "current_revision_id")
    private Long currentRevisionId;

    @Column(nullable = false)
    private boolean locked;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private PageStatus status = PageStatus.PENDING;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected WikiPage() {
    }

    public WikiPage(Long gameId, String slug, String title, PageStatus status) {
        this.gameId = gameId;
        this.slug = slug;
        this.title = title;
        this.status = status;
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

    /** Publishes a revision as the current content of the page. */
    public void publish(String newTitle, Long revisionId) {
        this.title = newTitle;
        this.currentRevisionId = revisionId;
        this.status = PageStatus.PUBLISHED;
    }

    public void markDeleted() {
        this.status = PageStatus.DELETED;
    }

    public void setLocked(boolean locked) {
        this.locked = locked;
    }

    public Long getId() {
        return id;
    }

    public Long getGameId() {
        return gameId;
    }

    public String getSlug() {
        return slug;
    }

    public String getTitle() {
        return title;
    }

    public Long getCurrentRevisionId() {
        return currentRevisionId;
    }

    public boolean isLocked() {
        return locked;
    }

    public PageStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
