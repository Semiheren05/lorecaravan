package com.semiheren.lorecaravan.build.internal.service;

import java.util.List;

import org.springframework.stereotype.Component;

import com.semiheren.lorecaravan.build.internal.dto.GameHeader;
import com.semiheren.lorecaravan.catalog.CatalogApi;
import com.semiheren.lorecaravan.catalog.GameSummary;
import com.semiheren.lorecaravan.catalog.PatchSummary;
import com.semiheren.lorecaravan.shared.error.NotFoundException;

/** Builds and recipes exist for published MMORPGs only; everything else is a 404. */
@Component
public class GameAccess {

    private final CatalogApi catalogApi;

    public GameAccess(CatalogApi catalogApi) {
        this.catalogApi = catalogApi;
    }

    public GameSummary requireMmoGame(String slug) {
        return catalogApi.findPublishedGame(slug).filter(GameSummary::isMmorpg)
                .orElseThrow(() -> new NotFoundException("Game has no builds"));
    }

    /** {@code patches} is newest first. */
    public GameHeader header(GameSummary game, List<PatchSummary> patches) {
        PatchSummary latest = patches.isEmpty() ? null : patches.get(0);
        return new GameHeader(game.id(), game.slug(), game.name(), latest == null ? null : latest.version(),
                latest == null ? null : latest.releasedAt());
    }
}
