package com.semiheren.lorecaravan.wiki.internal.dto;

import java.time.Instant;

/** A pending revision in the queue query (no names yet). */
public record QueueRow(Long id, Long gameId, String pageSlug, String pageTitle, Long authorId, String summary,
        Instant createdAt, boolean newPage) {
}
