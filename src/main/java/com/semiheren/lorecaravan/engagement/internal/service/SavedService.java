package com.semiheren.lorecaravan.engagement.internal.service;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.engagement.TargetInfo;
import com.semiheren.lorecaravan.engagement.TargetType;
import com.semiheren.lorecaravan.engagement.internal.dto.SavedItem;
import com.semiheren.lorecaravan.engagement.internal.dto.SavedPage;
import com.semiheren.lorecaravan.engagement.internal.entity.Favorite;
import com.semiheren.lorecaravan.engagement.internal.repository.FavoriteRepository;
import com.semiheren.lorecaravan.shared.web.PageParams;

/** The "Saved" list of a user. Titles and URLs are resolved per content type in one batch call each. */
@Service
public class SavedService {

    public static final int PAGE_SIZE = 20;

    private final FavoriteRepository favoriteRepository;
    private final TargetRegistry registry;

    public SavedService(FavoriteRepository favoriteRepository, TargetRegistry registry) {
        this.favoriteRepository = favoriteRepository;
        this.registry = registry;
    }

    /** Saved items, newest first. Items that are no longer visible stay in the list as unavailable entries (removable). */
    @Transactional(readOnly = true)
    public SavedPage page(long userId, String pageRaw) {
        Page<Favorite> favorites = favoriteRepository.findPageByUser(userId,
                PageRequest.of(PageParams.page(pageRaw), PAGE_SIZE));
        Map<TargetType, List<Long>> idsByType = new EnumMap<>(TargetType.class);
        favorites.forEach(f -> idsByType.computeIfAbsent(f.getId().targetType(), t -> new ArrayList<>())
                .add(f.getId().targetId()));
        Map<TargetType, Map<Long, TargetInfo>> resolved = new EnumMap<>(TargetType.class);
        idsByType.forEach((type, ids) -> resolved.put(type, registry.resolverFor(type).resolveAll(ids)));

        List<SavedItem> items = new ArrayList<>();
        for (Favorite favorite : favorites) {
            TargetInfo info = resolved.getOrDefault(favorite.getId().targetType(), Map.of())
                    .get(favorite.getId().targetId());
            TargetType type = favorite.getId().targetType();
            long targetId = favorite.getId().targetId();
            if (info != null && info.visible()) {
                items.add(new SavedItem(type.path(), targetId, info.title(), info.url(), favorite.getCreatedAt(), true));
            } else {
                // kept in the list (counts and paging stay consistent) so the user can remove it
                items.add(new SavedItem(type.path(), targetId, null, null, favorite.getCreatedAt(), false));
            }
        }
        return new SavedPage(items, favorites.getNumber(), favorites.getTotalPages(), favorites.getTotalElements());
    }
}
