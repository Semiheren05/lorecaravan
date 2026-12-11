package com.semiheren.lorecaravan.build.internal.service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.build.BuildApi;
import com.semiheren.lorecaravan.build.BuildSummary;
import com.semiheren.lorecaravan.build.internal.dto.BuildRow;
import com.semiheren.lorecaravan.build.internal.repository.BuildRepository;
import com.semiheren.lorecaravan.catalog.CatalogApi;
import com.semiheren.lorecaravan.catalog.GameSummary;

@Service
public class DefaultBuildApi implements BuildApi {

    private static final int MAX_LIMIT = 50;

    private final BuildRepository buildRepository;
    private final CatalogApi catalogApi;

    public DefaultBuildApi(BuildRepository buildRepository, CatalogApi catalogApi) {
        this.buildRepository = buildRepository;
        this.catalogApi = catalogApi;
    }

    @Override
    @Transactional(readOnly = true)
    public List<BuildSummary> trending(Collection<Long> gameIds, int limit) {
        if (gameIds == null || gameIds.isEmpty() || limit <= 0) {
            return List.of();
        }
        List<Long> ids = buildRepository.idsTrendingOfGames(gameIds, Math.min(limit, MAX_LIMIT));
        if (ids.isEmpty()) {
            return List.of();
        }
        List<BuildRow> rows = ListSupport.inOrder(ids, buildRepository.findRows(ids), BuildRow::id);
        return summaries(rows, visibleGames(rows.stream().map(BuildRow::gameId).collect(Collectors.toSet())));
    }

    /** Counts only builds of published MMORPG games, so the number always matches the visible list. */
    @Override
    @Transactional(readOnly = true)
    public long countByAuthor(long userId) {
        Set<Long> gameIds = visibleGames(Set.copyOf(buildRepository.findPublishedGameIdsByAuthor(userId))).keySet();
        return gameIds.isEmpty() ? 0 : buildRepository.countByAuthor(userId, gameIds);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BuildSummary> recentByAuthor(long userId, int limit) {
        if (limit <= 0) {
            return List.of();
        }
        Map<Long, GameSummary> games = visibleGames(Set.copyOf(buildRepository.findPublishedGameIdsByAuthor(userId)));
        if (games.isEmpty()) {
            return List.of();
        }
        return summaries(buildRepository.findRecentByAuthor(userId, games.keySet(),
                PageRequest.of(0, Math.min(limit, MAX_LIMIT))), games);
    }

    /** Published games among the ids that have builds (MMORPGs only). One catalog call. */
    private Map<Long, GameSummary> visibleGames(Set<Long> gameIds) {
        return catalogApi.findPublishedGames(gameIds).entrySet().stream()
                .filter(e -> e.getValue().isMmorpg())
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    /** Adds game and class names (one batched catalog call for the classes); builds of other games are dropped. */
    private List<BuildSummary> summaries(List<BuildRow> rows, Map<Long, GameSummary> games) {
        Set<Long> classIds = rows.stream().filter(row -> games.containsKey(row.gameId())).map(BuildRow::classId)
                .collect(Collectors.toSet());
        Map<Long, String> classNames = catalogApi.classNames(classIds);
        return rows.stream().filter(row -> games.containsKey(row.gameId())).map(row -> {
            GameSummary game = games.get(row.gameId());
            return new BuildSummary(row.id(), game.id(), game.slug(), game.name(), row.title(),
                    classNames.getOrDefault(row.classId(), "-"), row.playstyle().name(), row.score(),
                    row.createdAt(), BuildQueryService.buildUrl(game.slug(), row.id(), row.slug()));
        }).toList();
    }
}
