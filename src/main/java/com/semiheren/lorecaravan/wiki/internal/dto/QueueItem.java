package com.semiheren.lorecaravan.wiki.internal.dto;

import java.time.Instant;

public record QueueItem(long id, String gameSlug, String gameName, String pageTitle, String pageSlug, String author,
        String summary, Instant createdAt, boolean newPage) {
}
