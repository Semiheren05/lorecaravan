package com.semiheren.lorecaravan.catalog.internal.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** A user follows a game. Rows are written with an idempotent native insert (see the repository). */
@Entity
@Table(name = "game_follows")
public class GameFollow {

    @EmbeddedId
    private GameFollowId id;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    protected GameFollow() {
    }

    public GameFollowId getId() {
        return id;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
