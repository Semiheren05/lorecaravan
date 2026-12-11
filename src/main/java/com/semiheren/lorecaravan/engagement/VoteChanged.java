package com.semiheren.lorecaravan.engagement;

/**
 * Published in the voting transaction whenever a vote is created, changed or removed. Listeners run
 * synchronously inside that transaction (they keep denormalized scores and reputation consistent).
 *
 * @param type        content type
 * @param id          content id
 * @param ownerUserId author of the content, null if unknown
 * @param voterId     the voting user
 * @param delta       change of the content score (-2 to 2)
 */
public record VoteChanged(TargetType type, long id, Long ownerUserId, long voterId, int delta) {
}
