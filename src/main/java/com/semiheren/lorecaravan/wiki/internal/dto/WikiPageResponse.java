package com.semiheren.lorecaravan.wiki.internal.dto;

import java.time.Instant;
import java.util.List;

/**
 * A wiki page for display. {@code html} is sanitized output of the wiki renderer. {@code awaitingReview} is true for
 * a page whose first revision is not approved yet.
 */
public record WikiPageResponse(WikiGameHeader game, String slug, String title, String html,
        List<CategoryLink> categories, String lastEditor, Instant lastEditedAt, boolean locked,
        boolean awaitingReview, boolean canEdit, boolean canModerate, boolean hasPendingEdit, long revisionId) {
}
