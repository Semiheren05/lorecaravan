package com.semiheren.lorecaravan.engagement.internal.dto;

import java.util.List;

/** One page of the comments of a content item. {@code page} is zero-based. */
public record CommentSection(String typePath, long targetId, String targetUrl, List<CommentView> comments, int page,
        int totalPages, long total) {

    public boolean hasPrevious() {
        return page > 0;
    }

    public boolean hasNext() {
        return page + 1 < totalPages;
    }
}
