package com.semiheren.lorecaravan.catalog.internal.service;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.semiheren.lorecaravan.catalog.internal.repository.GameRepository;

/** Slug generation: NFD, accents stripped, lower case, only [a-z0-9-]. Game slugs are unique (-2, -3 ...). */
@Component
public class SlugService {

    public static final int GAME_SLUG_MAX = 120;
    public static final int TAG_SLUG_MAX = 80;

    /** Slugs that would collide with fixed routes below /games. */
    private static final Set<String> RESERVED = Set.of("request", "requests", "new");

    private final GameRepository gameRepository;

    public SlugService(GameRepository gameRepository) {
        this.gameRepository = gameRepository;
    }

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

    public static boolean isReserved(String slug) {
        return RESERVED.contains(slug);
    }

    /** A free game slug derived from the name; {@code excludeGameId} is the game being edited (or null). */
    public String uniqueGameSlug(String name, Long excludeGameId) {
        String base = slugify(name, GAME_SLUG_MAX - 5);
        if (base.isEmpty()) {
            base = "game";
        }
        String candidate = base;
        for (int i = 2; isTaken(candidate, excludeGameId); i++) {
            candidate = base + "-" + i;
        }
        return candidate;
    }

    public boolean isTaken(String slug, Long excludeGameId) {
        if (isReserved(slug)) {
            return true;
        }
        return excludeGameId == null ? gameRepository.existsBySlug(slug)
                : gameRepository.existsBySlugAndIdNot(slug, excludeGameId);
    }
}
