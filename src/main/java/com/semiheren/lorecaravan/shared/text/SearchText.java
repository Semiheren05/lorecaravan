package com.semiheren.lorecaravan.shared.text;

import java.util.Locale;

/**
 * Cleaning of free text that is used as a search term in LIKE queries: control characters (PostgreSQL rejects NUL
 * in text) are removed, the text is trimmed and cut to a maximum length.
 */
public final class SearchText {

    /** Longest search term that is used. */
    public static final int MAX_LENGTH = 100;

    private SearchText() {
    }

    /** The cleaned search term (at most {@link #MAX_LENGTH} characters); empty for null. Never null. */
    public static String clean(String raw) {
        return clean(raw, MAX_LENGTH);
    }

    public static String clean(String raw, int maxLength) {
        if (raw == null) {
            return "";
        }
        String text = raw.replaceAll("[\\p{Cntrl}\\p{Cc}]", "").strip();
        if (text.length() > maxLength) {
            text = text.substring(0, maxLength).strip();
        }
        return text;
    }

    /** {@code %text%} for a LIKE query with {@code escape '!'}: lower case, the characters ! % _ are escaped. */
    public static String likePattern(String cleaned) {
        String escaped = cleaned.toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_");
        return "%" + escaped + "%";
    }
}
