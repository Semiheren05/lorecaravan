package com.semiheren.lorecaravan.catalog.internal.dto;

import java.util.List;

/** One page of a list. {@code page} is zero-based. */
public record PageResponse<T>(List<T> items, int page, int totalPages, long totalElements) {

    public boolean hasPrevious() {
        return page > 0;
    }

    public boolean hasNext() {
        return page + 1 < totalPages;
    }
}
