package com.semiheren.lorecaravan.engagement.internal.entity;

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

import com.semiheren.lorecaravan.engagement.TargetType;

/** A comment on a content item; replies (one level) point to their parent. {@code body} is Markdown source. */
@Entity
@Table(name = "comments")
public class Comment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 32, updatable = false)
    private TargetType targetType;

    @Column(name = "target_id", nullable = false, updatable = false)
    private Long targetId;

    @Column(name = "author_id")
    private Long authorId;

    @Column(name = "parent_id", updatable = false)
    private Long parentId;

    @Column(nullable = false, columnDefinition = "text")
    private String body;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private CommentStatus status = CommentStatus.VISIBLE;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "edited_at")
    private Instant editedAt;

    protected Comment() {
    }

    public Comment(TargetType targetType, Long targetId, Long authorId, Long parentId, String body) {
        this.targetType = targetType;
        this.targetId = targetId;
        this.authorId = authorId;
        this.parentId = parentId;
        this.body = body;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public void edit(String newBody) {
        this.body = newBody;
        this.editedAt = Instant.now();
    }

    public void markDeleted() {
        this.status = CommentStatus.DELETED;
    }

    public Long getId() { return id; }
    public TargetType getTargetType() { return targetType; }
    public Long getTargetId() { return targetId; }
    public Long getAuthorId() { return authorId; }
    public Long getParentId() { return parentId; }
    public String getBody() { return body; }
    public CommentStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getEditedAt() { return editedAt; }
}
