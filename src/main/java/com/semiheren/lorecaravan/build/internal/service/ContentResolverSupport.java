package com.semiheren.lorecaravan.build.internal.service;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.semiheren.lorecaravan.build.internal.dto.ContentLink;
import com.semiheren.lorecaravan.build.internal.entity.ContentStatus;
import com.semiheren.lorecaravan.catalog.CatalogApi;
import com.semiheren.lorecaravan.catalog.GameSummary;
import com.semiheren.lorecaravan.engagement.TargetInfo;
import com.semiheren.lorecaravan.engagement.TargetType;

/** Turns content links into {@link TargetInfo} with one catalog call for all games involved. */
@Component
class ContentResolverSupport {

    private final CatalogApi catalogApi;

    ContentResolverSupport(CatalogApi catalogApi) {
        this.catalogApi = catalogApi;
    }

    Map<Long, TargetInfo> toInfos(TargetType type, List<ContentLink> links) {
        Set<Long> gameIds = links.stream().map(ContentLink::gameId).collect(Collectors.toSet());
        Map<Long, GameSummary> games = catalogApi.findPublishedGames(gameIds);
        Map<Long, TargetInfo> result = new HashMap<>();
        for (ContentLink link : links) {
            GameSummary game = games.get(link.gameId());
            boolean visible = link.status() == ContentStatus.PUBLISHED && game != null && game.isMmorpg();
            String section = type == TargetType.BUILD ? "builds" : "recipes";
            String url = game == null ? "/"
                    : "/games/" + game.slug() + "/" + section + "/" + link.id() + "-" + link.slug();
            result.put(link.id(),
                    new TargetInfo(type, link.id(), link.authorId(), link.gameId(), visible, url, link.title()));
        }
        return result;
    }

}
