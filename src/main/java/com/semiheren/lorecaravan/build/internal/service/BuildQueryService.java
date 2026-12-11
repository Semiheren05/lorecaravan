package com.semiheren.lorecaravan.build.internal.service;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.account.AccountApi;
import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.build.internal.dto.BuildCard;
import com.semiheren.lorecaravan.build.internal.dto.BuildDetailResponse;
import com.semiheren.lorecaravan.build.internal.dto.BuildListResponse;
import com.semiheren.lorecaravan.build.internal.dto.BuildRow;
import com.semiheren.lorecaravan.build.internal.dto.FilterOption;
import com.semiheren.lorecaravan.build.internal.dto.GameHeader;
import com.semiheren.lorecaravan.build.internal.dto.ListPage;
import com.semiheren.lorecaravan.build.internal.dto.ListRequest;
import com.semiheren.lorecaravan.build.internal.entity.Build;
import com.semiheren.lorecaravan.build.internal.entity.Playstyle;
import com.semiheren.lorecaravan.build.internal.mapper.ContentMapper;
import com.semiheren.lorecaravan.build.internal.repository.BuildRepository;
import com.semiheren.lorecaravan.catalog.CatalogApi;
import com.semiheren.lorecaravan.catalog.GameClassSummary;
import com.semiheren.lorecaravan.catalog.GameSummary;
import com.semiheren.lorecaravan.catalog.PatchSummary;
import com.semiheren.lorecaravan.engagement.EngagementApi;
import com.semiheren.lorecaravan.engagement.TargetType;
import com.semiheren.lorecaravan.shared.error.NotFoundException;
import com.semiheren.lorecaravan.shared.markdown.MarkdownRenderer;
import com.semiheren.lorecaravan.shared.web.PageParams;

/**
 * Read side of builds. The "Old patch" flag is computed here, without a query per build: all patches of the game
 * are loaded once and a build is old when its patch is not the newest one.
 */
@Service
public class BuildQueryService {

    public static final int DESCRIPTION_MAX = 20_000;

    private final BuildRepository buildRepository;
    private final CatalogApi catalogApi;
    private final AccountApi accountApi;
    private final EngagementApi engagementApi;
    private final GameAccess gameAccess;
    private final ContentMapper contentMapper;
    private final MarkdownRenderer markdown;
    private final MessageSource messages;

    public BuildQueryService(BuildRepository buildRepository, CatalogApi catalogApi, AccountApi accountApi,
            EngagementApi engagementApi, GameAccess gameAccess, ContentMapper contentMapper,
            MarkdownRenderer markdown, MessageSource messages) {
        this.messages = messages;
        this.buildRepository = buildRepository;
        this.catalogApi = catalogApi;
        this.accountApi = accountApi;
        this.engagementApi = engagementApi;
        this.gameAccess = gameAccess;
        this.contentMapper = contentMapper;
        this.markdown = markdown;
    }

    @Transactional(readOnly = true)
    public BuildListResponse list(String gameSlug, ListRequest request) {
        GameSummary game = gameAccess.requireMmoGame(gameSlug);
        List<PatchSummary> patches = catalogApi.patches(game.id());
        List<GameClassSummary> classes = catalogApi.classes(game.id());
        PatchSummary latest = patches.isEmpty() ? null : patches.get(0);

        GameClassSummary classFilter = classes.stream().filter(c -> c.slug().equals(request.getCls()))
                .findFirst().orElse(null);
        Playstyle style = Playstyle.parse(request.getPlaystyle()).orElse(null);
        boolean currentOnly = ListSupport.truthy(request.getCurrent()) && latest != null;
        PatchSummary patchFilter = currentOnly ? latest
                : patches.stream().filter(p -> p.version().equals(request.getPatch())).findFirst().orElse(null);
        String sort = ListSupport.sort(request.getSort());
        int page = PageParams.page(request.getPage());

        boolean anyClass = classFilter == null;
        long classId = anyClass ? 0L : classFilter.id();
        boolean anyStyle = style == null;
        Playstyle styleValue = anyStyle ? Playstyle.PVE : style;
        boolean anyPatch = patchFilter == null;
        long patchId = anyPatch ? 0L : patchFilter.id();

        long total = buildRepository.countFiltered(game.id(), anyClass, classId, anyStyle, styleValue, anyPatch,
                patchId);
        PageRequest pageable = PageRequest.of(page, ListSupport.PAGE_SIZE);
        List<Long> ids = switch (sort) {
            case ListSupport.SORT_NEW -> buildRepository.idsNewest(game.id(), anyClass, classId, anyStyle,
                    styleValue, anyPatch, patchId, pageable);
            case ListSupport.SORT_TRENDING -> buildRepository.idsTrending(game.id(), anyClass, classId, anyStyle,
                    styleValue.name(), anyPatch, patchId, ListSupport.PAGE_SIZE,
                    (long) page * ListSupport.PAGE_SIZE);
            default -> buildRepository.idsTop(game.id(), anyClass, classId, anyStyle, styleValue, anyPatch, patchId,
                    pageable);
        };
        List<BuildRow> rows = ids.isEmpty() ? List.of()
                : ListSupport.inOrder(ids, buildRepository.findRows(ids), BuildRow::id);

        Set<Long> authorIds = new HashSet<>();
        rows.forEach(row -> {
            if (row.authorId() != null) {
                authorIds.add(row.authorId());
            }
        });
        Map<Long, String> authors = accountApi.usernamesByIds(authorIds);
        Map<Long, String> classNames = classes.stream()
                .collect(Collectors.toMap(GameClassSummary::id, GameClassSummary::name));
        Map<Long, String> patchVersions = patches.stream()
                .collect(Collectors.toMap(PatchSummary::id, PatchSummary::version));
        Long latestId = latest == null ? null : latest.id();

        List<BuildCard> cards = rows.stream().map(row -> new BuildCard(row.id(), row.title(),
                buildUrl(game.slug(), row.id(), row.slug()), classNames.getOrDefault(row.classId(), "-"),
                row.playstyle().name(), patchVersions.getOrDefault(row.patchId(), "-"), row.score(),
                row.authorId() == null ? null : authors.get(row.authorId()), row.createdAt(),
                latestId != null && !latestId.equals(row.patchId()), row.markedOutdated())).toList();

        List<FilterOption> classOptions = classes.stream().map(c -> new FilterOption(c.slug(), c.name())).toList();
        List<FilterOption> patchOptions = patches.stream()
                .map(p -> new FilterOption(p.version(), p.version())).toList();
        return new BuildListResponse(gameAccess.header(game, patches),
                new ListPage<>(cards, page, ListSupport.totalPages(total), total), classOptions, patchOptions,
                classFilter == null ? "" : classFilter.slug(), style == null ? "" : style.name(),
                !currentOnly && patchFilter != null ? patchFilter.version() : "", currentOnly, sort);
    }

    @Transactional(readOnly = true)
    public BuildDetailResponse detail(String gameSlug, long id, CurrentUser viewer) {
        GameSummary game = gameAccess.requireMmoGame(gameSlug);
        Build build = buildRepository.findPublished(id, game.id())
                .orElseThrow(() -> new NotFoundException("Build not found"));
        List<PatchSummary> patches = catalogApi.patches(game.id());
        Map<Long, String> classNames = catalogApi.classes(game.id()).stream()
                .collect(Collectors.toMap(GameClassSummary::id, GameClassSummary::name));
        Map<Long, PatchSummary> patchById = patches.stream()
                .collect(Collectors.toMap(PatchSummary::id, Function.identity()));
        PatchSummary latest = patches.isEmpty() ? null : patches.get(0);
        PatchSummary patch = patchById.get(build.getPatchId());
        String author = build.getAuthorId() == null ? null
                : accountApi.usernamesByIds(List.of(build.getAuthorId())).get(build.getAuthorId());

        boolean signedIn = viewer != null;
        boolean isAuthor = signedIn && build.getAuthorId() != null && build.getAuthorId() == viewer.id();
        boolean moderator = signedIn && (viewer.hasRole("MODERATOR") || viewer.hasRole("ADMIN"));
        boolean editor = moderator || (signedIn && viewer.hasRole("EDITOR"));
        String className = classNames.getOrDefault(build.getClassId(), "-");
        String meta = build.getSummary() != null && !build.getSummary().isBlank() ? build.getSummary()
                : messages.getMessage("build.meta.detail", new Object[] {build.getTitle(), className,
                        build.getPlaystyle().name(), game.name()}, LocaleContextHolder.getLocale());
        return new BuildDetailResponse(build.getId(), build.getTitle(), build.getSlug(),
                buildUrl(game.slug(), build.getId(), build.getSlug()), gameAccess.header(game, patches), className,
                build.getPlaystyle().name(), patch == null ? "-" : patch.version(),
                latest != null && latest.id() != build.getPatchId(), build.isMarkedOutdated(),
                build.getSummary(), contentMapper.equipmentLines(build.getContent()),
                contentMapper.skillLines(build.getContent()), contentMapper.statLines(build.getContent()),
                markdown.render(build.getDescriptionMd(), DESCRIPTION_MAX), author, build.getCreatedAt(),
                build.getUpdatedAt(), isAuthor, isAuthor || moderator, editor, signedIn && !isAuthor,
                engagementApi.state(signedIn ? viewer.id() : null, TargetType.BUILD, build.getId()), meta);
    }

    /** Site-relative URL of a build page. */
    public static String buildUrl(String gameSlug, long id, String slug) {
        return "/games/" + gameSlug + "/builds/" + id + "-" + slug;
    }

    /** Header of the game page area (404 for games without builds). */
    @Transactional(readOnly = true)
    public GameHeader header(String gameSlug) {
        GameSummary game = gameAccess.requireMmoGame(gameSlug);
        return gameAccess.header(game, catalogApi.patches(game.id()));
    }
}
