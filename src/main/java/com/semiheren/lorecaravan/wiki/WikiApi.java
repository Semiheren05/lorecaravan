package com.semiheren.lorecaravan.wiki;

import java.util.List;

/** Public API of the wiki module (profile contributions, game statistics). Published content only. */
public interface WikiApi {

    /** Approved revisions the user wrote on published pages of published games. */
    long countApprovedByAuthor(long userId);

    /** Pages the user edited most recently (one entry per page, newest edit first). */
    List<WikiPageSummary> recentByAuthor(long userId, int limit);

    /** Published pages of a game. */
    long pageCount(long gameId);
}
