package com.semiheren.lorecaravan.wiki.internal.dto;

import java.util.List;

/** One page of a list. {@code page} is zero-based. */
public record PagedList<T>(List<T> items, int page, int totalPages, long totalElements) {

    public static <T> PagedList<T> of(List<T> items, int page, int pageSize, long total) {
        return new PagedList<>(items, page, (int) ((total + pageSize - 1) / pageSize), total);
    }

    public boolean hasPrevious() {
        return page > 0;
    }

    public boolean hasNext() {
        return page + 1 < totalPages;
    }
}
