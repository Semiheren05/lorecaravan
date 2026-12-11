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
import jakarta.persistence.Table;

/**
 * One edit of a page. The review fields are changed only by conditional update queries (see the repository), so
 * that two reviewers cannot both decide on the same revision.
 */
@Entity
@Table(name = "wiki_revisions")
public class WikiRevision {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "page_id", nullable = false, updatable = false)
    private Long pageId;

    @Column(name = "author_id", updatable = false)
    private Long authorId;

    @Column(name = "base_revision_id", updatable = false)
    private Long baseRevisionId;

    @Column(nullable = false, length = 160)
    private String title;

    @Column(name = "content_md", nullable = false, columnDefinition = "text")
    private String contentMd;

    @Column(length = 200)
    private String summary;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private RevisionStatus status = RevisionStatus.PENDING;

    /** Counts in-place replacements of a pending revision; changed only by the repository query. */
    @Column(nullable = false)
    private int version;

    @Column(name = "reviewer_id")
    private Long reviewerId;

    @Column(name = "review_note", length = 500)
    private String reviewNote;

    @Enumerated(EnumType.STRING)
    @Column(name = "reject_reason", length = 32)
    private RejectReason rejectReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    protected WikiRevision() {
    }

    public WikiRevision(Long pageId, Long authorId, Long baseRevisionId, String title, String contentMd,
            String summary) {
        this.pageId = pageId;
        this.authorId = authorId;
        this.baseRevisionId = baseRevisionId;
        this.title = title;
        this.contentMd = contentMd;
        this.summary = summary;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    /** Marks a revision that is created already approved (direct publishing by a trusted editor, revert). */
    public void approveOnCreate(Long reviewerId) {
        this.status = RevisionStatus.APPROVED;
        this.reviewerId = reviewerId;
        this.reviewedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Long getPageId() {
        return pageId;
    }

    public Long getAuthorId() {
        return authorId;
    }

    public Long getBaseRevisionId() {
        return baseRevisionId;
    }

    public String getTitle() {
        return title;
    }

    public String getContentMd() {
        return contentMd;
    }

    public String getSummary() {
        return summary;
    }

    public int getVersion() {
        return version;
    }

    public RevisionStatus getStatus() {
        return status;
    }

    public Long getReviewerId() {
        return reviewerId;
    }

    public String getReviewNote() {
        return reviewNote;
    }

    public RejectReason getRejectReason() {
        return rejectReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }
}
