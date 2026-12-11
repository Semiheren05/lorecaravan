package com.semiheren.lorecaravan.engagement;

/**
 * What the engagement module needs to know about a piece of content.
 *
 * @param type        content type
 * @param id          content id
 * @param ownerUserId author id, null when the author account is gone
 * @param gameId      game the content belongs to
 * @param visible     false for deleted, hidden or unpublished content
 * @param url         canonical page of the content (site-relative)
 * @param title       display title (used by the saved list)
 */
public record TargetInfo(TargetType type, long id, Long ownerUserId, long gameId, boolean visible, String url,
        String title) {
}
