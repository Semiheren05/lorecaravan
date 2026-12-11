package com.semiheren.lorecaravan.wiki.internal.service;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.catalog.CatalogApi;
import com.semiheren.lorecaravan.catalog.GameSummary;
import com.semiheren.lorecaravan.wiki.WikiApi;
import com.semiheren.lorecaravan.wiki.WikiPageSummary;
import com.semiheren.lorecaravan.wiki.internal.dto.AuthoredPageRow;
import com.semiheren.lorecaravan.wiki.internal.repository.WikiPageRepository;
import com.semiheren.lorecaravan.wiki.internal.repository.WikiRevisionRepository;

@Service
public class DefaultWikiApi implements WikiApi {

    private static final int MAX_LIMIT = 50;

    private final WikiRevisionRepository revisionRepository;
    private final WikiPageRepository pageRepository;
    private final CatalogApi catalogApi;

    public DefaultWikiApi(WikiRevisionRepository revisionRepository, WikiPageRepository pageRepository,
            CatalogApi catalogApi) {
        this.revisionRepository = revisionRepository;
        this.pageRepository = pageRepository;
        this.catalogApi = catalogApi;
    }

    /** Counts only revisions on published pages of published games, so the number matches the visible list. */
    @Override
    @Transactional(readOnly = true)
    public long countApprovedByAuthor(long userId) {
        Set<Long> gameIds = publishedGames(userId).keySet();
        return gameIds.isEmpty() ? 0 : revisionRepository.countApprovedByAuthor(userId, gameIds);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WikiPageSummary> recentByAuthor(long userId, int limit) {
        if (limit <= 0) {
            return List.of();
        }
        Map<Long, GameSummary> games = publishedGames(userId);
        if (games.isEmpty()) {
            return List.of();
        }
        List<AuthoredPageRow> rows = revisionRepository.recentPagesByAuthor(userId, games.keySet(),
                PageRequest.of(0, Math.min(limit, MAX_LIMIT)));
        return rows.stream().map(row -> {
            GameSummary game = games.get(row.gameId());
            return new WikiPageSummary(row.pageId(), game.id(), game.slug(), game.name(), row.title(),
                    WikiEditService.pageUrl(game.slug(), row.slug()), row.lastEdit());
        }).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public long pageCount(long gameId) {
        return pageRepository.countPublishedOfGame(gameId);
    }

    private Map<Long, GameSummary> publishedGames(long userId) {
        return catalogApi.findPublishedGames(Set.copyOf(revisionRepository.findPublishedGameIdsByAuthor(userId)));
    }
}
