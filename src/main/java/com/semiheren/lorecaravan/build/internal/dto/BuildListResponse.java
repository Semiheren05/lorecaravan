package com.semiheren.lorecaravan.build.internal.dto;

import java.util.List;

/** The builds tab: one page of cards plus the filter state and options. */
public record BuildListResponse(GameHeader game, ListPage<BuildCard> page, List<FilterOption> classes,
        List<FilterOption> patches, String classFilter, String playstyleFilter, String patchFilter,
        boolean currentOnly, String sort) {
}
