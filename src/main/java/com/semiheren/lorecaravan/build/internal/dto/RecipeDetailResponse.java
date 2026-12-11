package com.semiheren.lorecaravan.build.internal.dto;

import java.time.Instant;
import java.util.List;

import com.semiheren.lorecaravan.engagement.EngagementState;

/** Everything of the recipe detail page. {@code stepsHtml} is sanitized Markdown output. */
public record RecipeDetailResponse(long id, String itemName, String slug, String url, GameHeader game,
        String profession, Integer requiredLevel, String patchVersion, boolean oldPatch,
        List<IngredientLine> ingredients, String stepsHtml, String authorName, Instant createdAt, Instant updatedAt,
        boolean canEdit, boolean canDelete, boolean canVote, EngagementState engage, String metaDescription) {
}
