package com.semiheren.lorecaravan.shared.web;

/** Lenient parsing of the {@code page} query parameter: garbage never causes an error. */
public final class PageParams {

    /** Upper bound for the page number (avoids offset overflow). */
    public static final int MAX_PAGE = 10_000;

    private PageParams() {
    }

    /** Zero-based page number clamped to [0, {@link #MAX_PAGE}]; missing or malformed input gives 0. */
    public static int page(String raw) {
        if (raw == null || raw.isBlank()) {
            return 0;
        }
        String value = raw.trim();
        try {
            return (int) Math.min(Math.max(0L, Long.parseLong(value)), MAX_PAGE);
        } catch (NumberFormatException e) {
            // a digit string that overflows long is clamped; anything else is ignored
            return value.matches("\\d+") ? MAX_PAGE : 0;
        }
    }
}
