package com.semiheren.lorecaravan.engagement.internal.service;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.engagement.EngagementApi;
import com.semiheren.lorecaravan.engagement.EngagementState;
import com.semiheren.lorecaravan.engagement.TargetType;
import com.semiheren.lorecaravan.engagement.VoteSummary;
import com.semiheren.lorecaravan.engagement.internal.repository.CommentRepository;
import com.semiheren.lorecaravan.engagement.internal.repository.FavoriteRepository;
import com.semiheren.lorecaravan.engagement.internal.repository.VoteRepository;

@Service
public class DefaultEngagementApi implements EngagementApi {

    private final VoteRepository voteRepository;
    private final CommentRepository commentRepository;
    private final FavoriteRepository favoriteRepository;

    public DefaultEngagementApi(VoteRepository voteRepository, CommentRepository commentRepository,
            FavoriteRepository favoriteRepository) {
        this.voteRepository = voteRepository;
        this.commentRepository = commentRepository;
        this.favoriteRepository = favoriteRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, VoteSummary> voteSummary(TargetType type, Collection<Long> ids) {
        Map<Long, VoteSummary> result = new HashMap<>();
        if (ids == null || ids.isEmpty()) {
            return result;
        }
        voteRepository.countByTargets(type, ids)
                .forEach(row -> result.put(row.targetId(), new VoteSummary(row.upvotes(), row.downvotes())));
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, Integer> userVotes(long userId, TargetType type, Collection<Long> ids) {
        Map<Long, Integer> result = new HashMap<>();
        if (ids == null || ids.isEmpty()) {
            return result;
        }
        voteRepository.findUserVotes(userId, type, ids)
                .forEach(vote -> result.put(vote.getId().targetId(), vote.getValue()));
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, Long> commentCount(TargetType type, Collection<Long> ids) {
        Map<Long, Long> result = new HashMap<>();
        if (ids == null || ids.isEmpty()) {
            return result;
        }
        commentRepository.countVisible(type, ids).forEach(row -> result.put(row.targetId(), row.count()));
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isFavorite(long userId, TargetType type, long id) {
        return !favoriteRepository.findTargetIds(userId, type, List.of(id)).isEmpty();
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Long> favoriteIds(long userId, TargetType type, Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(favoriteRepository.findTargetIds(userId, type, ids));
    }

    @Override
    @Transactional(readOnly = true)
    public EngagementState state(Long userId, TargetType type, long id) {
        VoteSummary votes = voteSummary(type, List.of(id)).getOrDefault(id, VoteSummary.EMPTY);
        if (userId == null) {
            return new EngagementState(type, id, votes, 0, false);
        }
        int myVote = userVotes(userId, type, List.of(id)).getOrDefault(id, 0);
        return new EngagementState(type, id, votes, myVote, isFavorite(userId, type, id));
    }
}
