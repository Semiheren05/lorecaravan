package com.semiheren.lorecaravan.engagement;

import java.util.Collection;
import java.util.Map;
import java.util.Set;

/** Public API of the engagement module. All methods are batch-friendly (no query per item). */
public interface EngagementApi {

    /** Vote counts per id; ids without votes are absent. */
    Map<Long, VoteSummary> voteSummary(TargetType type, Collection<Long> ids);

    /** Vote (-1 or 1) of the user per id; ids the user did not vote on are absent. */
    Map<Long, Integer> userVotes(long userId, TargetType type, Collection<Long> ids);

    /** Number of visible comments per id (replies included); ids without comments are absent. */
    Map<Long, Long> commentCount(TargetType type, Collection<Long> ids);

    boolean isFavorite(long userId, TargetType type, long id);

    /** Ids the user saved, among the given ones. */
    Set<Long> favoriteIds(long userId, TargetType type, Collection<Long> ids);

    /** State of the vote/save box; {@code userId} may be null for anonymous viewers. */
    EngagementState state(Long userId, TargetType type, long id);
}
