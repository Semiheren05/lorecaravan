package com.semiheren.lorecaravan.catalog.internal.service;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.catalog.internal.dto.FollowStateResponse;
import com.semiheren.lorecaravan.catalog.internal.dto.GameCardResponse;
import com.semiheren.lorecaravan.catalog.internal.entity.Game;
import com.semiheren.lorecaravan.catalog.internal.entity.GameStatus;
import com.semiheren.lorecaravan.catalog.internal.repository.GameFollowRepository;
import com.semiheren.lorecaravan.catalog.internal.repository.GameRepository;
import com.semiheren.lorecaravan.shared.error.NotFoundException;

/** Following games (HES-04). Both operations are idempotent. */
@Service
public class FollowService {

    private static final Logger log = LoggerFactory.getLogger(FollowService.class);

    private final GameRepository gameRepository;
    private final GameFollowRepository followRepository;
    private final GameQueryService queryService;

    public FollowService(GameRepository gameRepository, GameFollowRepository followRepository,
            GameQueryService queryService) {
        this.gameRepository = gameRepository;
        this.followRepository = followRepository;
        this.queryService = queryService;
    }

    @Transactional
    public FollowStateResponse follow(String slug, long userId, boolean admin) {
        Game game = visibleGame(slug, admin);
        if (followRepository.insertIgnore(userId, game.getId()) > 0) {
            log.info("Game followed: gameId={} userId={}", game.getId(), userId);
        }
        return new FollowStateResponse(game.getSlug(), true, followRepository.countFollowers(game.getId()));
    }

    @Transactional
    public FollowStateResponse unfollow(String slug, long userId, boolean admin) {
        Game game = visibleGame(slug, admin);
        if (followRepository.deleteFollow(userId, game.getId()) > 0) {
            log.info("Game unfollowed: gameId={} userId={}", game.getId(), userId);
        }
        return new FollowStateResponse(game.getSlug(), false, followRepository.countFollowers(game.getId()));
    }

    @Transactional(readOnly = true)
    public List<GameCardResponse> followedGames(long userId) {
        return queryService.cards(followRepository.findFollowedCards(userId));
    }

    private Game visibleGame(String slug, boolean admin) {
        return gameRepository.findBySlug(slug)
                .filter(game -> game.getStatus() == GameStatus.PUBLISHED || admin)
                .orElseThrow(() -> new NotFoundException("Game not found"));
    }
}
