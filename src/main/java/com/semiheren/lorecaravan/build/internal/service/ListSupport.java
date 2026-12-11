package com.semiheren.lorecaravan.build.internal.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Small helpers shared by the build and recipe list services. */
final class ListSupport {

    static final int PAGE_SIZE = 20;
    static final String SORT_TOP = "top";
    static final String SORT_NEW = "new";
    static final String SORT_TRENDING = "trending";

    private ListSupport() {
    }

    static String sort(String raw) {
        if (SORT_NEW.equals(raw) || SORT_TRENDING.equals(raw)) {
            return raw;
        }
        return SORT_TOP;
    }

    static boolean truthy(String raw) {
        return raw != null && (raw.equalsIgnoreCase("true") || raw.equalsIgnoreCase("on") || raw.equals("1"));
    }

    static int totalPages(long total) {
        return (int) ((total + PAGE_SIZE - 1) / PAGE_SIZE);
    }

    /** Rows in the order of {@code ids} (the page order); ids without a row are skipped. */
    static <R> List<R> inOrder(List<Long> ids, List<R> rows, Function<R, Long> idOf) {
        Map<Long, R> byId = new HashMap<>();
        rows.forEach(row -> byId.put(idOf.apply(row), row));
        return ids.stream().map(byId::get).filter(java.util.Objects::nonNull).toList();
    }
}
