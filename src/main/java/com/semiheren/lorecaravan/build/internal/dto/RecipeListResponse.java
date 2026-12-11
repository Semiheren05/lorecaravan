package com.semiheren.lorecaravan.build.internal.dto;

import java.util.List;

/** The recipes tab: one page of cards plus the filter state and options. */
public record RecipeListResponse(GameHeader game, ListPage<RecipeCard> page, List<FilterOption> professions,
        List<FilterOption> patches, String professionFilter, String patchFilter, boolean currentOnly, String sort) {
}
