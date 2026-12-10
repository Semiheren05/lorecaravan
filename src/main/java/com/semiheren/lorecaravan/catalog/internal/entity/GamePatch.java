package com.semiheren.lorecaravan.catalog.internal.entity;

import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "game_patches")
public class GamePatch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "game_id", nullable = false, updatable = false)
    private Long gameId;

    @Column(nullable = false, length = 40)
    private String version;

    @Column(length = 200)
    private String title;

    @Column(name = "released_at", nullable = false)
    private LocalDate releasedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected GamePatch() {
    }

    public GamePatch(Long gameId, String version, String title, LocalDate releasedAt) {
        this.gameId = gameId;
        this.version = version;
        this.title = title;
        this.releasedAt = releasedAt;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Long getGameId() {
        return gameId;
    }

    public String getVersion() {
        return version;
    }

    public String getTitle() {
        return title;
    }

    public LocalDate getReleasedAt() {
        return releasedAt;
    }
}
