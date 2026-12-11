package com.semiheren.lorecaravan.engagement.internal.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.engagement.EngagementApi;
import com.semiheren.lorecaravan.engagement.TargetInfo;
import com.semiheren.lorecaravan.engagement.TargetType;
import com.semiheren.lorecaravan.engagement.internal.dto.EngageResult;
import com.semiheren.lorecaravan.engagement.internal.repository.FavoriteRepository;

/** Saving content items (favorites). Both operations are idempotent. */
@Service
public class FavoriteService {

    private static final Logger log = LoggerFactory.getLogger(FavoriteService.class);

    private final FavoriteRepository favoriteRepository;
    private final TargetRegistry registry;
    private final EngagementApi engagementApi;

    public FavoriteService(FavoriteRepository favoriteRepository, TargetRegistry registry,
            EngagementApi engagementApi) {
        this.favoriteRepository = favoriteRepository;
        this.registry = registry;
        this.engagementApi = engagementApi;
    }

    @Transactional
    public EngageResult favorite(long userId, TargetType type, long targetId) {
        TargetInfo info = registry.requireVisible(type, targetId);
        if (favoriteRepository.insertIgnore(userId, type.name(), targetId) == 1) {
            log.info("Favorite added: userId={} type={} id={}", userId, type, targetId);
        }
        return new EngageResult(engagementApi.state(userId, type, targetId), info.url(), canVote(userId, info));
    }

    /** Removing works even when the content is no longer visible (cleans up the saved list). */
    @Transactional
    public EngageResult unfavorite(long userId, TargetType type, long targetId) {
        TargetInfo info = registry.resolverFor(type).resolve(targetId).orElse(null);
        if (favoriteRepository.deleteFavorite(userId, type, targetId) > 0) {
            log.info("Favorite removed: userId={} type={} id={}", userId, type, targetId);
        }
        return new EngageResult(engagementApi.state(userId, type, targetId), info == null ? "/" : info.url(),
                canVote(userId, info));
    }

    /** The signed-in user may vote unless the content is their own. */
    private static boolean canVote(long userId, TargetInfo info) {
        return info == null || info.ownerUserId() == null || info.ownerUserId() != userId;
    }
}
