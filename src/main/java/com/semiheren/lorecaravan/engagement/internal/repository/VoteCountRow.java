package com.semiheren.lorecaravan.engagement.internal.repository;

/** Vote counts of one target (query projection). */
public record VoteCountRow(Long targetId, Long upvotes, Long downvotes) {
}
