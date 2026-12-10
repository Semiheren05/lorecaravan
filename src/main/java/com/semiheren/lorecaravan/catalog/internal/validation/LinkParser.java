package com.semiheren.lorecaravan.catalog.internal.validation;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Parses the "links" field: one http(s) URL per line, at most {@value #MAX_LINKS}. */
public final class LinkParser {

    public static final int MAX_LINKS = 5;
    private static final int MAX_LENGTH = 500;

    private LinkParser() {
    }

    /** Returns the trimmed, non-empty lines, or null when the input is not acceptable. */
    public static List<String> parseOrNull(String raw) {
        List<String> links = new ArrayList<>();
        if (raw == null || raw.isBlank()) {
            return links;
        }
        for (String line : raw.split("\\R")) {
            String link = line.trim();
            if (link.isEmpty()) {
                continue;
            }
            if (!isHttpUrl(link) || links.size() >= MAX_LINKS) {
                return null;
            }
            links.add(link);
        }
        return links;
    }

    private static boolean isHttpUrl(String link) {
        if (link.length() > MAX_LENGTH) {
            return false;
        }
        try {
            URI uri = new URI(link);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            return (scheme.equals("http") || scheme.equals("https")) && uri.getHost() != null;
        } catch (URISyntaxException e) {
            return false;
        }
    }
}
