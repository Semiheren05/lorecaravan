package com.semiheren.lorecaravan.wiki.internal.dto;

public record CategoryPageResponse(WikiGameHeader game, String categorySlug, String categoryName,
        PagedList<PageRow> pages) {
}
