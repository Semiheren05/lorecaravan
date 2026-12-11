package com.semiheren.lorecaravan.shared.text;

import java.text.Normalizer;
import java.util.Locale;

/** Slug generation: NFD, accents stripped, lower case, only [a-z0-9-]. */
public final class Slugify {

    private Slugify() {
    }

    /** Slug of {@code input}, cut at {@code maxLength}; empty when nothing usable is left. Never null. */
    public static String slugify(String input, int maxLength) {
        if (input == null) {
            return "";
        }
        String text = input.replace('ı', 'i').replace('İ', 'I').replace('ł', 'l').replace('Ł', 'L')
                .replace('ø', 'o').replace('Ø', 'O').replace('đ', 'd').replace('Đ', 'D').replace("ß", "ss");
        text = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        text = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        if (text.length() > maxLength) {
            text = text.substring(0, maxLength).replaceAll("-+$", "");
        }
        return text;
    }
}
