package com.semiheren.lorecaravan.wiki.internal.dto;

import java.time.Instant;

/** A page an author edited, with the time of the author's latest approved edit. */
public record AuthoredPageRow(Long pageId, Long gameId, String slug, String title, Instant lastEdit) {
}
