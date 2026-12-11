package com.semiheren.lorecaravan.wiki.internal.dto;

/**
 * Everything of the review page. {@code diffToBase} compares the base revision with the proposal (an empty base
 * for a new page); {@code diffToCurrent} is set when the page changed after the edit was made.
 */
public record ReviewResponse(WikiGameHeader game, long revisionId, String pageSlug, String pageTitle, String newTitle,
        boolean newPage, String author, String summary, java.time.Instant createdAt, String status,
        String reviewNote, String rejectReason, String html, DiffResult diffToBase, boolean pageChanged,
        DiffResult diffToCurrent, boolean canDecide, int version) {
}
