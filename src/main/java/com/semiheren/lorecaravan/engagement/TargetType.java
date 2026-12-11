package com.semiheren.lorecaravan.engagement;

import java.util.Arrays;
import java.util.Optional;

/**
 * Kinds of content that can be voted on, commented on and saved. {@code path} is the segment used in URLs.
 * More types (wiki pages, threads, posts, recommendations) are added when those modules arrive.
 */
public enum TargetType {
    BUILD("build"),
    RECIPE("recipe");

    private final String path;

    TargetType(String path) {
        this.path = path;
    }

    public String path() {
        return path;
    }

    /** Parses a URL segment (case-insensitive); empty for unknown values. */
    public static Optional<TargetType> fromPath(String value) {
        if (value == null) {
            return Optional.empty();
        }
        return Arrays.stream(values()).filter(t -> t.path.equalsIgnoreCase(value)).findFirst();
    }
}
