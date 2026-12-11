package com.semiheren.lorecaravan.engagement.internal.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/** A user's vote (+1 or -1) on a content item. Rows are created with an idempotent native insert. */
@Entity
@Table(name = "votes")
public class Vote {

    @EmbeddedId
    private VoteId id;

    @Column(nullable = false)
    private short value;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Vote() {
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public VoteId getId() {
        return id;
    }

    public int getValue() {
        return value;
    }

    public void setValue(int value) {
        this.value = (short) value;
    }
}
