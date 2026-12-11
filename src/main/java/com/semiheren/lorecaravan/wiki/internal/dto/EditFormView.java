package com.semiheren.lorecaravan.wiki.internal.dto;

/**
 * What the edit form needs. {@code pageSlug} is null for a new page. {@code ownPending} is true when the form shows
 * the member's own pending edit (saving replaces it).
 */
public record EditFormView(WikiGameHeader game, String pageSlug, String pageTitle, WikiEditForm form,
        boolean ownPending, boolean reviewer, String existingPageSlug) {
}
