package com.semiheren.lorecaravan.wiki;

/**
 * Published when a reviewer approves or rejects a pending revision (the notification module listens to it).
 *
 * @param authorId     author of the revision (null when the account is gone)
 * @param rejectReason name of the reject reason; null when approved
 * @param pageUrl      site-relative page of the wiki page
 */
public record WikiRevisionReviewed(long revisionId, long pageId, long gameId, String pageTitle, String pageUrl,
        Long authorId, long reviewerId, boolean approved, String rejectReason, String reviewNote) {
}
