package com.semiheren.lorecaravan.wiki;

import java.time.Instant;

/**
 * A wiki page as shown outside the wiki module (profile).
 *
 * @param url       site-relative page of the wiki page
 * @param updatedAt time of the last approved edit by the person asked about
 */
public record WikiPageSummary(long pageId, long gameId, String gameSlug, String gameName, String title, String url,
        Instant updatedAt) {
}
