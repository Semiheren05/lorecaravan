package com.semiheren.lorecaravan.wiki.internal.dto;

import java.time.Instant;

/** A page in a list. */
public record PageRow(String slug, String title, Instant updatedAt) {
}
