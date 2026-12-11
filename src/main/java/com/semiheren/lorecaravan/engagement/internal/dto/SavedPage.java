package com.semiheren.lorecaravan.engagement.internal.dto;

import java.util.List;

/** One page of saved items. {@code page} is zero-based. */
public record SavedPage(List<SavedItem> items, int page, int totalPages, long total) {

    public boolean hasPrevious() {
        return page > 0;
    }

    public boolean hasNext() {
        return page + 1 < totalPages;
    }
}
