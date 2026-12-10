package com.semiheren.lorecaravan.catalog.internal.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

/** A member's request to add a missing game. */
@Entity
@Table(name = "game_requests")
public class GameRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "requester_id")
    private Long requesterId;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(columnDefinition = "text")
    private String links;

    @Column(length = 1000)
    private String note;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private RequestStatus status = RequestStatus.PENDING;

    @Column(name = "reviewer_id")
    private Long reviewerId;

    @Column(name = "review_note", length = 500)
    private String reviewNote;

    @Column(name = "created_game_id")
    private Long createdGameId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    protected GameRequest() {
    }

    public GameRequest(Long requesterId, String name, String links, String note) {
        this.requesterId = requesterId;
        this.name = name;
        this.links = links;
        this.note = note;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public void approve(Long reviewerId, Long createdGameId) {
        this.status = RequestStatus.APPROVED;
        this.reviewerId = reviewerId;
        this.createdGameId = createdGameId;
        this.reviewedAt = Instant.now();
    }

    public void reject(Long reviewerId, String reviewNote) {
        this.status = RequestStatus.REJECTED;
        this.reviewerId = reviewerId;
        this.reviewNote = reviewNote;
        this.reviewedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Long getRequesterId() {
        return requesterId;
    }

    public String getName() {
        return name;
    }

    public String getLinks() {
        return links;
    }

    public String getNote() {
        return note;
    }

    public RequestStatus getStatus() {
        return status;
    }

    public String getReviewNote() {
        return reviewNote;
    }

    public Long getCreatedGameId() {
        return createdGameId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }
}
