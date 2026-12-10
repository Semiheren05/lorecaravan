package com.semiheren.lorecaravan.catalog;

/** Minimal view of a published game for other modules (builds, wiki, discussion). */
public record GameSummary(long id, String slug, String name, boolean isMmorpg) {
}
