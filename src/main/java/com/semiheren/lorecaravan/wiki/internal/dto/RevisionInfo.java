package com.semiheren.lorecaravan.wiki.internal.dto;

import java.time.Instant;

/** Short description of a revision in the diff and review pages. */
public record RevisionInfo(long id, String title, String author, String summary, Instant createdAt, String status) {
}
