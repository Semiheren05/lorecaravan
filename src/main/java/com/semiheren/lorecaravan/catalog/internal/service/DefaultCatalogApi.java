package com.semiheren.lorecaravan.catalog.internal.service;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.catalog.CatalogApi;
import com.semiheren.lorecaravan.catalog.GameClassSummary;
import com.semiheren.lorecaravan.catalog.GameSummary;
import com.semiheren.lorecaravan.catalog.PatchSummary;
import com.semiheren.lorecaravan.catalog.internal.mapper.GameMapper;
import com.semiheren.lorecaravan.catalog.internal.repository.GameClassRepository;
import com.semiheren.lorecaravan.catalog.internal.repository.GameFollowRepository;
import com.semiheren.lorecaravan.catalog.internal.repository.GamePatchRepository;
import com.semiheren.lorecaravan.catalog.internal.repository.GameRepository;

@Service
public class DefaultCatalogApi implements CatalogApi {

    private final GameRepository gameRepository;
    private final GameFollowRepository followRepository;
    private final GamePatchRepository patchRepository;
    private final GameClassRepository classRepository;
    private final GameMapper mapper;

    public DefaultCatalogApi(GameRepository gameRepository, GameFollowRepository followRepository,
            GamePatchRepository patchRepository, GameClassRepository classRepository, GameMapper mapper) {
        this.gameRepository = gameRepository;
        this.followRepository = followRepository;
        this.patchRepository = patchRepository;
        this.classRepository = classRepository;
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
    public Map<Long, GameSummary> findPublishedGames(Collection<Long> gameIds) {
        Map<Long, GameSummary> result = new HashMap<>();
        if (gameIds == null || gameIds.isEmpty()) {
            return result;
        }
        gameRepository.findPublishedSummariesByIds(gameIds).forEach(game -> result.put(game.id(), game));
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PatchSummary> latestPatch(long gameId) {
        return patchRepository.findPublishedByGameId(gameId, PageRequest.of(0, 1)).stream().findFirst()
                .map(mapper::toPatchSummary);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PatchSummary> patches(long gameId) {
        return patchRepository.findPublishedByGameId(gameId, Pageable.unpaged()).stream()
                .map(mapper::toPatchSummary).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<GameClassSummary> classes(long gameId) {
        return classRepository.findByGameIdOrdered(gameId).stream()
                .map(c -> new GameClassSummary(c.getId(), c.getSlug(), c.getName())).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, String> classNames(Collection<Long> classIds) {
        Map<Long, String> result = new HashMap<>();
        if (classIds == null || classIds.isEmpty()) {
            return result;
        }
        classRepository.findAllById(classIds).forEach(c -> result.put(c.getId(), c.getName()));
        return result;
    }
}
