package com.semiheren.lorecaravan.engagement;

/**
 * Everything the vote/save box of one content item shows.
 *
 * @param myVote   -1, 0 or 1 (0 for anonymous viewers)
 * @param favorite whether the viewer saved the item
 */
public record EngagementState(TargetType type, long id, VoteSummary votes, int myVote, boolean favorite) {

    public String path() {
        return type.path();
    }

    public long score() {
        return votes.score();
    }
}
