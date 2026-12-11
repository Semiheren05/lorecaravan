package com.semiheren.lorecaravan.wiki.internal.dto;

import java.time.Instant;

/** A revision in the history list; {@code previousId} is the revision to compare with (null for the oldest). */
public record HistoryItem(long id, String status, String author, String summary, Instant createdAt, boolean current,
        Long previousId, boolean canRevert) {
}
