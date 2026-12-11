package com.semiheren.lorecaravan.engagement.internal.dto;

import com.semiheren.lorecaravan.engagement.EngagementState;

/**
 * New state of the vote/save box plus the content page (redirect target for non-HTMX requests).
 *
 * @param canVote false when the signed-in user is the author of the content
 */
public record EngageResult(EngagementState state, String targetUrl, boolean canVote) {
}
