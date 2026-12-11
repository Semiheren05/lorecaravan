package com.semiheren.lorecaravan.engagement.internal.dto;

import java.time.Instant;
import java.util.List;

/**
 * One comment as rendered. {@code bodyHtml} is sanitized Markdown output; {@code rawBody} is only set when the
 * viewer may edit the comment.
 */
public record CommentView(long id, String authorName, String bodyHtml, String rawBody, Instant createdAt,
        Instant editedAt, boolean deleted, boolean canEdit, boolean canDelete, List<CommentView> replies) {
}
