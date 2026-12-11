package com.semiheren.lorecaravan.wiki.internal.dto;

import java.time.Instant;

import com.semiheren.lorecaravan.wiki.internal.entity.RevisionStatus;

/** A revision in the history query (no names yet). */
public record HistoryRow(Long id, RevisionStatus status, Long authorId, String summary, Instant createdAt) {
}
