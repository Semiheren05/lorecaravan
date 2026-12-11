package com.semiheren.lorecaravan.wiki.internal.web;

import java.util.Set;

/** The {@code notice} query parameter of redirects: only known names turn into a message key. */
final class WikiNotices {

    private static final Set<String> KNOWN = Set.of("submitted", "published", "reverted", "locked", "unlocked",
            "deleted", "nochange", "approved", "rejected", "reviewed", "changed");

    private WikiNotices() {
    }

    /** Message key for the notice, or null for missing and unknown values. */
    static String key(String raw) {
        return raw != null && KNOWN.contains(raw) ? "wiki.notice." + raw : null;
    }
}
