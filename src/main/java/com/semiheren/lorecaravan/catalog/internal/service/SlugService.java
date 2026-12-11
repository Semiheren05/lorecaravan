package com.semiheren.lorecaravan.catalog.internal.service;

import java.util.Set;

import org.springframework.stereotype.Component;

import com.semiheren.lorecaravan.catalog.internal.repository.GameRepository;
import com.semiheren.lorecaravan.shared.text.Slugify;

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
        return Slugify.slugify(input, maxLength);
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
