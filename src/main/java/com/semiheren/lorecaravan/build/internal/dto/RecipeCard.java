package com.semiheren.lorecaravan.build.internal.dto;

import java.time.Instant;

public record RecipeCard(long id, String itemName, String url, String profession, Integer requiredLevel,
        String patchVersion, int score, String authorName, Instant createdAt, boolean oldPatch) {
}
