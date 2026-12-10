package com.semiheren.lorecaravan.catalog.internal.dto;

/** Query parameters of the public game list. All fields are optional; unknown values are ignored. */
public record GameListRequest(String genre, String platform, Boolean mmorpg, String sort, Integer page) {
}
