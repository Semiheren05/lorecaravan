package com.semiheren.lorecaravan.wiki.internal.dto;

import java.util.List;

public record QueueResponse(PagedList<QueueItem> items, List<QueueGameOption> games, String gameFilter) {
}
