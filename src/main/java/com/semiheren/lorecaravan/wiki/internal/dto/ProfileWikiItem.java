package com.semiheren.lorecaravan.wiki.internal.dto;

import java.time.Instant;

public record ProfileWikiItem(String title, String url, String gameName, Instant updatedAt) {
}
