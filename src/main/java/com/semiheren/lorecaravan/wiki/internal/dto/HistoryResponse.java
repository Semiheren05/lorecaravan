package com.semiheren.lorecaravan.wiki.internal.dto;

public record HistoryResponse(WikiGameHeader game, String pageSlug, String pageTitle, PagedList<HistoryItem> items) {
}
