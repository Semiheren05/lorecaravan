package com.semiheren.lorecaravan.catalog.internal.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.catalog.internal.dto.FollowStateResponse;
import com.semiheren.lorecaravan.catalog.internal.dto.GameCardResponse;
import com.semiheren.lorecaravan.catalog.internal.dto.GameCardRow;
import com.semiheren.lorecaravan.catalog.internal.dto.GameListRequest;
import com.semiheren.lorecaravan.catalog.internal.dto.GameListResponse;
import com.semiheren.lorecaravan.catalog.internal.dto.GamePageResponse;
import com.semiheren.lorecaravan.catalog.internal.dto.GameTab;
import com.semiheren.lorecaravan.catalog.internal.dto.OptionResponse;
import com.semiheren.lorecaravan.catalog.internal.dto.PageResponse;
import com.semiheren.lorecaravan.catalog.internal.entity.Game;
import com.semiheren.lorecaravan.catalog.internal.entity.GameFollowId;
import com.semiheren.lorecaravan.catalog.internal.entity.GamePatch;
import com.semiheren.lorecaravan.catalog.internal.entity.GameStatus;
import com.semiheren.lorecaravan.catalog.internal.mapper.GameMapper;
import com.semiheren.lorecaravan.catalog.internal.repository.GameFollowRepository;
import com.semiheren.lorecaravan.catalog.internal.repository.GamePatchRepository;
import com.semiheren.lorecaravan.catalog.internal.repository.GameRepository;
import com.semiheren.lorecaravan.catalog.internal.repository.GenreRepository;
import com.semiheren.lorecaravan.catalog.internal.repository.PlatformRepository;
import com.semiheren.lorecaravan.shared.error.NotFoundException;
import com.semiheren.lorecaravan.shared.media.MediaService;

/** Public read side: game list and game pages. */
@Service
public class GameQueryService {

    public static final int PAGE_SIZE = 24;
    /** Upper bound for the page number; larger values are clamped (avoids offset overflow). */
    public static final int MAX_PAGE = 10_000;
    public static final String SORT_NAME = "name";
    public static final String SORT_NEWEST = "newest";

    private final GameRepository gameRepository;
    private final GenreRepository genreRepository;
    private final PlatformRepository platformRepository;
    private final GamePatchRepository patchRepository;
    private final GameFollowRepository followRepository;
    private final MediaService mediaService;
    private final GameMapper mapper;

    public GameQueryService(GameRepository gameRepository, GenreRepository genreRepository,
            PlatformRepository platformRepository, GamePatchRepository patchRepository,
            GameFollowRepository followRepository, MediaService mediaService, GameMapper mapper) {
        this.gameRepository = gameRepository;
        this.genreRepository = genreRepository;
        this.platformRepository = platformRepository;
        this.patchRepository = patchRepository;
        this.followRepository = followRepository;
        this.mediaService = mediaService;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public GameListResponse list(GameListRequest request) {
        String genre = blankToNull(request.genre());
        String platform = blankToNull(request.platform());
        boolean mmorpg = Boolean.TRUE.equals(request.mmorpg());
        String sort = SORT_NEWEST.equals(request.sort()) ? SORT_NEWEST : SORT_NAME;
        int page = request.page() == null ? 0 : Math.min(Math.max(0, request.page()), MAX_PAGE);

        Sort order = SORT_NEWEST.equals(sort)
                ? Sort.by(Sort.Order.desc("releaseDate").nullsLast(), Sort.Order.asc("name").ignoreCase(),
                        Sort.Order.asc("id"))
                : Sort.by(Sort.Order.asc("name").ignoreCase(), Sort.Order.asc("id"));
        Pageable pageable = PageRequest.of(page, PAGE_SIZE, order);
        Page<GameCardRow> rows = gameRepository.findPublishedCards(genre == null, genre == null ? "" : genre,
                platform == null, platform == null ? "" : platform, !mmorpg, pageable);

        PageResponse<GameCardResponse> cards = new PageResponse<>(cards(rows.getContent()), rows.getNumber(),
                rows.getTotalPages(), rows.getTotalElements());
        List<OptionResponse> genres = genreRepository.findAllByOrderByNameAsc().stream().map(mapper::toOption).toList();
        List<OptionResponse> platforms = platformRepository.findAllByOrderByNameAsc().stream()
                .map(mapper::toOption).toList();
        return new GameListResponse(cards, genres, platforms, genre, platform, mmorpg, sort);
    }

    /** Builds card DTOs for a list of rows with one genre query and one cover query (no N+1). */
    @Transactional(readOnly = true)
    public List<GameCardResponse> cards(List<GameCardRow> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        List<Long> ids = rows.stream().map(GameCardRow::id).toList();
        Map<Long, List<String>> genres = new LinkedHashMap<>();
        gameRepository.findGenresOf(ids)
                .forEach(row -> genres.computeIfAbsent(row.gameId(), k -> new ArrayList<>()).add(row.genreName()));
        Set<Long> coverIds = new HashSet<>();
        rows.forEach(row -> {
            if (row.coverMediaId() != null) {
                coverIds.add(row.coverMediaId());
            }
        });
        Map<Long, String> coverKeys = mediaService.keysByIds(coverIds);
        return rows.stream().map(row -> mapper.toCard(row, coverKeys, genres)).toList();
    }

    /**
     * Loads a game page. Drafts are visible to admins only; the builds tab exists for MMORPGs only.
     *
     * @param userId viewer id or null for anonymous visitors
     */
    @Transactional(readOnly = true)
    public GamePageResponse getGamePage(String slug, GameTab tab, Long userId, boolean admin) {
        Game game = gameRepository.findWithRelationsBySlug(slug)
                .filter(found -> found.getStatus() == GameStatus.PUBLISHED || admin)
                .orElseThrow(() -> new NotFoundException("Game not found"));
        if (tab == GameTab.BUILDS && !game.isMmorpg()) {
            throw new NotFoundException("Game has no builds tab");
        }
        String coverKey = game.getCoverMediaId() == null ? null
                : mediaService.keysByIds(List.of(game.getCoverMediaId())).get(game.getCoverMediaId());
        GamePatch latest = game.isMmorpg()
                ? patchRepository.findFirstByGameIdOrderByReleasedAtDescIdDesc(game.getId()).orElse(null)
                : null;
        boolean following = userId != null && followRepository.existsById(new GameFollowId(userId, game.getId()));
        FollowStateResponse follow = new FollowStateResponse(game.getSlug(), following,
                followRepository.countFollowers(game.getId()));
        return mapper.toPage(game, coverKey, latest, follow);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
