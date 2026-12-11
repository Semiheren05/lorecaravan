package com.semiheren.lorecaravan.build.internal.dto;

import java.time.Instant;

/** Light view of a recipe for lists. */
public record RecipeRow(Long id, Long gameId, String itemName, String slug, String profession, Integer requiredLevel,
        Long patchId, int score, Long authorId, Instant createdAt) {
}
