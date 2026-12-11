package com.semiheren.lorecaravan.engagement;

/** Vote counts of one content item. */
public record VoteSummary(long upvotes, long downvotes) {

    public static final VoteSummary EMPTY = new VoteSummary(0, 0);

    public long score() {
        return upvotes - downvotes;
    }
}
