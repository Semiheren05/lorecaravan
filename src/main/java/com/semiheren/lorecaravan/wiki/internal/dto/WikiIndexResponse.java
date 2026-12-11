package com.semiheren.lorecaravan.wiki.internal.dto;

import java.util.List;

public record WikiIndexResponse(WikiGameHeader game, PagedList<PageRow> pages, String query,
        List<CategoryRow> categories) {
}
