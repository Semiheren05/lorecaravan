package com.semiheren.lorecaravan.catalog;

import java.util.Optional;
import java.util.Set;

/** Public API of the catalog module for use by other modules. Only published games are visible through it. */
public interface CatalogApi {

    /** Ids of the published games the user follows. */
    Set<Long> followedGameIds(long userId);

    Optional<GameSummary> findPublishedGame(String slug);

    Optional<GameSummary> findPublishedGame(long gameId);

    /** The newest patch of the game (by release date), if any. */
    Optional<PatchSummary> latestPatch(long gameId);
}
