package com.semiheren.lorecaravan.build.internal.service;

import java.text.Normalizer;
import java.util.Locale;

/** Slug generation for build and recipe URLs: accents stripped, lower case, only [a-z0-9-]. */
final class Slugs {

    private Slugs() {
    }

    static String of(String input, int maxLength, String fallback) {
        String text = input == null ? "" : input.replace('ı', 'i').replace('İ', 'I').replace("ß", "ss");
        text = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        text = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        if (text.length() > maxLength) {
            text = text.substring(0, maxLength).replaceAll("-+$", "");
        }
        return text.isEmpty() ? fallback : text;
    }
}
