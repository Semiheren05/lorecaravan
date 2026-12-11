package com.semiheren.lorecaravan.catalog;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Public API of the catalog module for use by other modules. Only published games are visible through it. */
public interface CatalogApi {

    /** Ids of the published games the user follows. */
    Set<Long> followedGameIds(long userId);

    Optional<GameSummary> findPublishedGame(String slug);

    Optional<GameSummary> findPublishedGame(long gameId);

    /** Published games by id in one query (unknown and unpublished ids are absent). */
    Map<Long, GameSummary> findPublishedGames(Collection<Long> gameIds);

    /** The newest patch of the game (by release date), if any. */
    Optional<PatchSummary> latestPatch(long gameId);

    /** All patches of a published game, newest first (empty for unknown games and drafts). */
    List<PatchSummary> patches(long gameId);

    /**
     * Character classes of the game ordered by sort order and name. Does not check that the game is published:
     * call it only for games whose access was already verified (for example through {@link #findPublishedGame}).
     */
    List<GameClassSummary> classes(long gameId);

    /** Class names by class id in one query (unknown ids are absent). Names only, no game information. */
    Map<Long, String> classNames(Collection<Long> classIds);
}
