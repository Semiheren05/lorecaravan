package com.semiheren.lorecaravan.build;

import java.time.Instant;

/**
 * A build as shown outside the build module (home page, profile).
 *
 * @param url site-relative page of the build
 */
public record BuildSummary(long id, long gameId, String gameSlug, String gameName, String title, String className,
        String playstyle, int score, Instant createdAt, String url) {
}
