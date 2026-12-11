package com.semiheren.lorecaravan.engagement.internal.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** A saved content item. Rows are created with an idempotent native insert. */
@Entity
@Table(name = "favorites")
public class Favorite {

    @EmbeddedId
    private FavoriteId id;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    protected Favorite() {
    }

    public FavoriteId getId() {
        return id;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
