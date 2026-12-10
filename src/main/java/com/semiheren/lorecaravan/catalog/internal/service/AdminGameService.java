package com.semiheren.lorecaravan.catalog.internal.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.semiheren.lorecaravan.catalog.internal.dto.AdminDashboardResponse;
import com.semiheren.lorecaravan.catalog.internal.dto.AdminGameEdit;
import com.semiheren.lorecaravan.catalog.internal.dto.AdminGameResponse;
import com.semiheren.lorecaravan.catalog.internal.dto.AdminGameRow;
import com.semiheren.lorecaravan.catalog.internal.dto.GameForm;
import com.semiheren.lorecaravan.catalog.internal.dto.OptionResponse;
import com.semiheren.lorecaravan.catalog.internal.dto.PageResponse;
import com.semiheren.lorecaravan.catalog.internal.entity.Game;
import com.semiheren.lorecaravan.catalog.internal.entity.GameRequest;
import com.semiheren.lorecaravan.catalog.internal.entity.GameStatus;
import com.semiheren.lorecaravan.catalog.internal.entity.RequestStatus;
import com.semiheren.lorecaravan.catalog.internal.entity.Tag;
import com.semiheren.lorecaravan.catalog.internal.exception.CatalogException;
import com.semiheren.lorecaravan.catalog.internal.exception.CatalogException.Reason;
import com.semiheren.lorecaravan.catalog.internal.mapper.GameMapper;
import com.semiheren.lorecaravan.catalog.internal.repository.GameRepository;
import com.semiheren.lorecaravan.catalog.internal.repository.GameRequestRepository;
import com.semiheren.lorecaravan.catalog.internal.repository.GenreRepository;
import com.semiheren.lorecaravan.catalog.internal.repository.PlatformRepository;
import com.semiheren.lorecaravan.catalog.internal.repository.TagRepository;
import com.semiheren.lorecaravan.shared.error.NotFoundException;
import com.semiheren.lorecaravan.shared.media.MediaService;
import com.semiheren.lorecaravan.shared.media.StoredMedia;

/** Admin management of games. Callers must be authorized (ROLE_ADMIN) before reaching this service. */
@Service
public class AdminGameService {

    public static final int PAGE_SIZE = 25;
    private static final int MAX_TAGS = 20;

    private static final Logger log = LoggerFactory.getLogger(AdminGameService.class);

    private final GameRepository gameRepository;
    private final GenreRepository genreRepository;
    private final PlatformRepository platformRepository;
    private final TagRepository tagRepository;
    private final GameRequestRepository requestRepository;
    private final SlugService slugService;
    private final MediaService mediaService;
    private final GameMapper mapper;

    public AdminGameService(GameRepository gameRepository, GenreRepository genreRepository,
            PlatformRepository platformRepository, TagRepository tagRepository,
            GameRequestRepository requestRepository, SlugService slugService, MediaService mediaService,
            GameMapper mapper) {
        this.gameRepository = gameRepository;
        this.genreRepository = genreRepository;
        this.platformRepository = platformRepository;
        this.tagRepository = tagRepository;
        this.requestRepository = requestRepository;
        this.slugService = slugService;
        this.mediaService = mediaService;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public AdminDashboardResponse dashboard() {
        return new AdminDashboardResponse(requestRepository.countByStatus(RequestStatus.PENDING),
                gameRepository.count(), gameRepository.countByStatus(GameStatus.PUBLISHED));
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminGameRow> list(String query, int page) {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        String escaped = needle.replace("!", "!!").replace("%", "!%").replace("_", "!_");
        Page<AdminGameRow> rows = gameRepository.searchForAdmin("%" + escaped + "%",
                PageRequest.of(Math.min(Math.max(0, page), GameQueryService.MAX_PAGE), PAGE_SIZE,
                        Sort.by(Sort.Order.asc("name").ignoreCase(), Sort.Order.asc("id"))));
        return new PageResponse<>(rows.getContent(), rows.getNumber(), rows.getTotalPages(), rows.getTotalElements());
    }

    @Transactional(readOnly = true)
    public List<OptionResponse> genreOptions() {
        return genreRepository.findAllByOrderByNameAsc().stream().map(mapper::toOption).toList();
    }

    @Transactional(readOnly = true)
    public List<OptionResponse> platformOptions() {
        return platformRepository.findAllByOrderByNameAsc().stream().map(mapper::toOption).toList();
    }

    @Transactional(readOnly = true)
    public AdminGameEdit getEdit(long id) {
        Game game = load(id);
        return new AdminGameEdit(toAdminGame(game), mapper.toForm(game), genreOptions(), platformOptions());
    }

    @Transactional(readOnly = true)
    public AdminGameResponse getHeader(long id) {
        return toAdminGame(load(id));
    }

    /**
     * Creates a draft game. When {@code requestId} is given, that pending request is marked approved in the same
     * transaction.
     *
     * @return the new game id
     */
    @Transactional
    public long create(GameForm form, Long requestId, long adminId) {
        GameRequest request = null;
        if (requestId != null) {
            request = requestRepository.findByIdForUpdate(requestId)
                    .orElseThrow(() -> new NotFoundException("Request not found"));
            if (request.getStatus() != RequestStatus.PENDING) {
                throw new CatalogException(Reason.REQUEST_NOT_PENDING);
            }
        }
        String slug = blank(form.getSlug()) ? slugService.uniqueGameSlug(form.getName(), null) : explicitSlug(form.getSlug(), null);
        Game game = new Game(slug, form.getName().trim());
        mapper.applyScalars(game, form);
        applyRelations(game, form);
        gameRepository.save(game);
        if (request != null) {
            if (requestRepository.approveIfPending(requestId, adminId, game.getId(), Instant.now()) == 0) {
                log.warn("Game request already handled, rolling back game creation: requestId={}", requestId);
                throw new CatalogException(Reason.REQUEST_NOT_PENDING);
            }
            log.info("Game request approved: requestId={} gameId={} adminId={}", requestId, game.getId(), adminId);
        }
        log.info("Game created: gameId={} slug={} adminId={}", game.getId(), slug, adminId);
        return game.getId();
    }

    @Transactional
    public void update(long id, GameForm form) {
        Game game = load(id);
        if (!blank(form.getSlug()) && !form.getSlug().equals(game.getSlug())) {
            game.setSlug(explicitSlug(form.getSlug(), id));
        }
        mapper.applyScalars(game, form);
        applyRelations(game, form);
        game.touch();
        log.info("Game updated: gameId={}", id);
    }

    @Transactional
    public void setStatus(long id, GameStatus status) {
        Game game = gameRepository.findById(id).orElseThrow(() -> new NotFoundException("Game not found"));
        game.setStatus(status);
        game.touch();
        log.info("Game status changed: gameId={} status={}", id, status);
    }

    /** Stores a new cover image and removes the previous one. Throws InvalidMediaException for bad files. */
    @Transactional
    public void replaceCover(long id, MultipartFile file, long adminId) {
        Game game = gameRepository.findById(id).orElseThrow(() -> new NotFoundException("Game not found"));
        StoredMedia stored = mediaService.upload(file, adminId);
        Long previous = game.getCoverMediaId();
        game.setCoverMediaId(stored.id());
        game.touch();
        gameRepository.flush();
        mediaService.delete(previous);
        log.info("Game cover replaced: gameId={} mediaId={}", id, stored.id());
    }

    private AdminGameResponse toAdminGame(Game game) {
        String key = game.getCoverMediaId() == null ? null
                : mediaService.keysByIds(List.of(game.getCoverMediaId())).get(game.getCoverMediaId());
        return mapper.toAdminGame(game, key);
    }

    private Game load(long id) {
        return gameRepository.findWithRelationsById(id).orElseThrow(() -> new NotFoundException("Game not found"));
    }

    private String explicitSlug(String raw, Long excludeId) {
        String slug = SlugService.slugify(raw, SlugService.GAME_SLUG_MAX);
        if (slug.isEmpty() || slugService.isTaken(slug, excludeId)) {
            throw new CatalogException(Reason.SLUG_TAKEN);
        }
        return slug;
    }

    private void applyRelations(Game game, GameForm form) {
        game.getGenres().clear();
        if (form.getGenreIds() != null && !form.getGenreIds().isEmpty()) {
            game.getGenres().addAll(genreRepository.findAllById(form.getGenreIds()));
        }
        game.getPlatforms().clear();
        if (form.getPlatformIds() != null && !form.getPlatformIds().isEmpty()) {
            game.getPlatforms().addAll(platformRepository.findAllById(form.getPlatformIds()));
        }
        game.getTags().clear();
        game.getTags().addAll(resolveTags(form.getTags()));
    }

    /** Comma-separated tag names; tags that do not exist yet are created (slug derived from the name). */
    private Set<Tag> resolveTags(String raw) {
        Map<String, String> wanted = new LinkedHashMap<>();
        if (raw != null) {
            for (String part : raw.split(",")) {
                String name = part.strip().replaceAll("\\s+", " ");
                if (name.length() > 80) {
                    name = name.substring(0, 80);
                }
                String slug = SlugService.slugify(name, SlugService.TAG_SLUG_MAX);
                if (!slug.isEmpty() && wanted.size() < MAX_TAGS) {
                    wanted.putIfAbsent(slug, name);
                }
            }
        }
        Set<Tag> result = new HashSet<>();
        if (wanted.isEmpty()) {
            return result;
        }
        List<Tag> existing = tagRepository.findAllBySlugIn(wanted.keySet());
        Set<String> known = new HashSet<>();
        for (Tag tag : existing) {
            known.add(tag.getSlug());
            result.add(tag);
        }
        List<Tag> created = new ArrayList<>();
        wanted.forEach((slug, name) -> {
            if (!known.contains(slug)) {
                created.add(new Tag(slug, name));
            }
        });
        result.addAll(tagRepository.saveAll(created));
        return result;
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
