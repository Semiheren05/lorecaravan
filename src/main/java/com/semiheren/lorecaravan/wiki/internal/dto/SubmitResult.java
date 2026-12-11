package com.semiheren.lorecaravan.wiki.internal.dto;

/** Outcome of a save: {@code published} is false when the revision waits for review. */
public record SubmitResult(String pageUrl, boolean published) {
}
