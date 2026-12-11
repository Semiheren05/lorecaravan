package com.semiheren.lorecaravan.engagement.internal.dto;

import java.time.Instant;

/**
 * One entry of the saved list. When the content is no longer visible, {@code available} is false and
 * {@code title}/{@code url} are null: only the "Remove" action is offered.
 */
public record SavedItem(String typePath, long targetId, String title, String url, Instant savedAt,
        boolean available) {
}
