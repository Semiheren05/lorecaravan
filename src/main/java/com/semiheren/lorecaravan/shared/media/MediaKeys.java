package com.semiheren.lorecaravan.shared.media;

import java.util.regex.Pattern;

/** Validation of storage keys: a random UUID plus an extension; user file names are never used. */
public final class MediaKeys {

    public static final Pattern PATTERN = Pattern.compile("^[a-f0-9-]{36}\\.(png|jpg|webp)$");

    private MediaKeys() {
    }

    public static boolean isValid(String key) {
        return key != null && PATTERN.matcher(key).matches();
    }

    public static String urlFor(String key) {
        return "/media/" + key;
    }
}
