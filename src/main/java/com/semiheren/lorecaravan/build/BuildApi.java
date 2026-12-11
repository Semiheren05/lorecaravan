package com.semiheren.lorecaravan.build;

import java.util.Collection;
import java.util.List;

/** Public API of the build module (home page trending builds, profile contributions). Published content only. */
public interface BuildApi {

    /** The best builds by trending score across the given games (builds of unpublished games are left out). */
    List<BuildSummary> trending(Collection<Long> gameIds, int limit);

    long countByAuthor(long userId);

    /** Newest builds of an author. */
    List<BuildSummary> recentByAuthor(long userId, int limit);
}
