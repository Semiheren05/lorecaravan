package com.semiheren.lorecaravan.build.internal.dto;

import java.time.Instant;

import com.semiheren.lorecaravan.build.internal.entity.Playstyle;

/** Light view of a build for lists (no JSON content, no description). */
public record BuildRow(Long id, Long gameId, String title, String slug, Long classId, Long patchId,
        Playstyle playstyle, int score, Long authorId, Instant createdAt, boolean markedOutdated) {
}
