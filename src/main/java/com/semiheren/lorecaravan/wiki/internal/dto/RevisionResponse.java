package com.semiheren.lorecaravan.wiki.internal.dto;

import java.time.Instant;
import java.util.List;

/** One revision rendered for display. {@code status} is the name of the revision status. */
public record RevisionResponse(WikiGameHeader game, String pageSlug, String pageTitle, long id, String title,
        String html, List<CategoryLink> categories, String author, String summary, Instant createdAt, String status,
        boolean current, boolean canRevert) {
}
