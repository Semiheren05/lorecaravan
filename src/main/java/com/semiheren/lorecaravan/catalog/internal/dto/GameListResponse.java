package com.semiheren.lorecaravan.catalog.internal.dto;

import java.util.List;

import org.springframework.web.util.UriComponentsBuilder;

public record GameListResponse(PageResponse<GameCardResponse> games, List<OptionResponse> genres,
        List<OptionResponse> platforms, String genre, String platform, boolean mmorpg, String sort) {

    /** Link to another page of the same list; empty filters are left out of the query string. */
    public String pageUrl(int page) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromPath("/games");
        if (genre != null && !genre.isBlank()) {
            builder.queryParam("genre", genre);
        }
        if (platform != null && !platform.isBlank()) {
            builder.queryParam("platform", platform);
        }
        if (mmorpg) {
            builder.queryParam("mmorpg", "true");
        }
        if (sort != null && !sort.isBlank()) {
            builder.queryParam("sort", sort);
        }
        builder.queryParam("page", page);
        return builder.encode().build().toUriString();
    }
}
