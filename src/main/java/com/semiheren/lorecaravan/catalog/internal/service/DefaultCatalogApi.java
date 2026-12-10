package com.semiheren.lorecaravan.catalog.internal.service;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.catalog.CatalogApi;
import com.semiheren.lorecaravan.catalog.GameSummary;
import com.semiheren.lorecaravan.catalog.PatchSummary;
import com.semiheren.lorecaravan.catalog.internal.mapper.GameMapper;
import com.semiheren.lorecaravan.catalog.internal.repository.GameFollowRepository;
import com.semiheren.lorecaravan.catalog.internal.repository.GamePatchRepository;
import com.semiheren.lorecaravan.catalog.internal.repository.GameRepository;

@Service
public class DefaultCatalogApi implements CatalogApi {

    private final GameRepository gameRepository;
    private final GameFollowRepository followRepository;
    private final GamePatchRepository patchRepository;
    private final GameMapper mapper;

    public DefaultCatalogApi(GameRepository gameRepository, GameFollowRepository followRepository,
            GamePatchRepository patchRepository, GameMapper mapper) {
        this.gameRepository = gameRepository;
        this.followRepository = followRepository;
        this.patchRepository = patchRepository;
        this.mapper = mapper;
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Long> followedGameIds(long userId) {
        return new HashSet<>(followRepository.findFollowedPublishedGameIds(userId));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<GameSummary> findPublishedGame(String slug) {
        return gameRepository.findPublishedSummaryBySlug(slug);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<GameSummary> findPublishedGame(long gameId) {
        return gameRepository.findPublishedSummaryById(gameId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PatchSummary> latestPatch(long gameId) {
        return patchRepository.findPublishedByGameId(gameId, PageRequest.of(0, 1)).stream().findFirst()
                .map(mapper::toPatchSummary);
    }
}
