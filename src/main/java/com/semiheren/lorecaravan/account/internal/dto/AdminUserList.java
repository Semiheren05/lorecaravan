package com.semiheren.lorecaravan.account.internal.dto;

import java.util.List;

/** One page of the admin user list. {@code page} is zero-based. */
public record AdminUserList(List<AdminUserRow> items, int page, int totalPages, long totalElements, String query) {

    public boolean hasPrevious() {
        return page > 0;
    }

    public boolean hasNext() {
        return page + 1 < totalPages;
    }
}
