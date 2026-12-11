package com.semiheren.lorecaravan.build.internal.service;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.account.AccountApi;
import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.build.internal.dto.FilterOption;
import com.semiheren.lorecaravan.build.internal.dto.ListPage;
import com.semiheren.lorecaravan.build.internal.dto.ListRequest;
import com.semiheren.lorecaravan.build.internal.dto.RecipeCard;
import com.semiheren.lorecaravan.build.internal.dto.RecipeDetailResponse;
import com.semiheren.lorecaravan.build.internal.dto.RecipeListResponse;
import com.semiheren.lorecaravan.build.internal.dto.RecipeRow;
import com.semiheren.lorecaravan.build.internal.entity.Recipe;
import com.semiheren.lorecaravan.build.internal.mapper.ContentMapper;
import com.semiheren.lorecaravan.build.internal.repository.RecipeRepository;
import com.semiheren.lorecaravan.catalog.CatalogApi;
import com.semiheren.lorecaravan.catalog.GameSummary;
import com.semiheren.lorecaravan.catalog.PatchSummary;
import com.semiheren.lorecaravan.engagement.EngagementApi;
import com.semiheren.lorecaravan.engagement.TargetType;
import com.semiheren.lorecaravan.shared.error.NotFoundException;
import com.semiheren.lorecaravan.shared.markdown.MarkdownRenderer;
import com.semiheren.lorecaravan.shared.web.PageParams;

/** Read side of recipes (same approach as {@link BuildQueryService}). */
@Service
public class RecipeQueryService {

    public static final int STEPS_MAX = 10_000;

    private final RecipeRepository recipeRepository;
    private final CatalogApi catalogApi;
    private final AccountApi accountApi;
    private final EngagementApi engagementApi;
    private final GameAccess gameAccess;
    private final ContentMapper contentMapper;
    private final MarkdownRenderer markdown;
    private final MessageSource messages;

    public RecipeQueryService(RecipeRepository recipeRepository, CatalogApi catalogApi, AccountApi accountApi,
            EngagementApi engagementApi, GameAccess gameAccess, ContentMapper contentMapper,
            MarkdownRenderer markdown, MessageSource messages) {
        this.messages = messages;
        this.recipeRepository = recipeRepository;
        this.catalogApi = catalogApi;
        this.accountApi = accountApi;
        this.engagementApi = engagementApi;
        this.gameAccess = gameAccess;
        this.contentMapper = contentMapper;
        this.markdown = markdown;
    }

    @Transactional(readOnly = true)
    public RecipeListResponse list(String gameSlug, ListRequest request) {
        GameSummary game = gameAccess.requireMmoGame(gameSlug);
        List<PatchSummary> patches = catalogApi.patches(game.id());
        List<String> professions = recipeRepository.findProfessions(game.id());
        PatchSummary latest = patches.isEmpty() ? null : patches.get(0);

        String profession = professions.contains(request.getProfession()) ? request.getProfession() : null;
        boolean currentOnly = ListSupport.truthy(request.getCurrent()) && latest != null;
        PatchSummary patchFilter = currentOnly ? latest
                : patches.stream().filter(p -> p.version().equals(request.getPatch())).findFirst().orElse(null);
        String sort = ListSupport.sort(request.getSort());
        int page = PageParams.page(request.getPage());

        boolean anyProfession = profession == null;
        String professionValue = anyProfession ? "" : profession;
        boolean anyPatch = patchFilter == null;
        long patchId = anyPatch ? 0L : patchFilter.id();

        long total = recipeRepository.countFiltered(game.id(), anyProfession, professionValue, anyPatch, patchId);
        PageRequest pageable = PageRequest.of(page, ListSupport.PAGE_SIZE);
        List<Long> ids = switch (sort) {
            case ListSupport.SORT_NEW -> recipeRepository.idsNewest(game.id(), anyProfession, professionValue,
                    anyPatch, patchId, pageable);
            case ListSupport.SORT_TRENDING -> recipeRepository.idsTrending(game.id(), anyProfession,
                    professionValue, anyPatch, patchId, ListSupport.PAGE_SIZE, (long) page * ListSupport.PAGE_SIZE);
            default -> recipeRepository.idsTop(game.id(), anyProfession, professionValue, anyPatch, patchId,
                    pageable);
        };
        List<RecipeRow> rows = ids.isEmpty() ? List.of()
                : ListSupport.inOrder(ids, recipeRepository.findRows(ids), RecipeRow::id);

        Set<Long> authorIds = new HashSet<>();
        rows.forEach(row -> {
            if (row.authorId() != null) {
                authorIds.add(row.authorId());
            }
        });
        Map<Long, String> authors = accountApi.usernamesByIds(authorIds);
        Map<Long, String> patchVersions = patches.stream()
                .collect(Collectors.toMap(PatchSummary::id, PatchSummary::version));
        Long latestId = latest == null ? null : latest.id();

        List<RecipeCard> cards = rows.stream().map(row -> new RecipeCard(row.id(), row.itemName(),
                recipeUrl(game.slug(), row.id(), row.slug()), row.profession(), row.requiredLevel(),
                patchVersions.getOrDefault(row.patchId(), "-"), row.score(),
                row.authorId() == null ? null : authors.get(row.authorId()), row.createdAt(),
                latestId != null && !latestId.equals(row.patchId()))).toList();

        return new RecipeListResponse(gameAccess.header(game, patches),
                new ListPage<>(cards, page, ListSupport.totalPages(total), total),
                professions.stream().map(p -> new FilterOption(p, p)).toList(),
                patches.stream().map(p -> new FilterOption(p.version(), p.version())).toList(),
                profession == null ? "" : profession, !currentOnly && patchFilter != null ? patchFilter.version() : "",
                currentOnly, sort);
    }

    @Transactional(readOnly = true)
    public RecipeDetailResponse detail(String gameSlug, long id, CurrentUser viewer) {
        GameSummary game = gameAccess.requireMmoGame(gameSlug);
        Recipe recipe = recipeRepository.findPublished(id, game.id())
                .orElseThrow(() -> new NotFoundException("Recipe not found"));
        List<PatchSummary> patches = catalogApi.patches(game.id());
        PatchSummary latest = patches.isEmpty() ? null : patches.get(0);
        PatchSummary patch = patches.stream().filter(p -> p.id() == recipe.getPatchId()).findFirst()
                .orElse(null);
        String author = recipe.getAuthorId() == null ? null
                : accountApi.usernamesByIds(List.of(recipe.getAuthorId())).get(recipe.getAuthorId());
        boolean signedIn = viewer != null;
        boolean isAuthor = signedIn && recipe.getAuthorId() != null && recipe.getAuthorId() == viewer.id();
        boolean moderator = signedIn && (viewer.hasRole("MODERATOR") || viewer.hasRole("ADMIN"));
        String meta = messages.getMessage("recipe.meta.detail", new Object[] {recipe.getItemName(),
                recipe.getProfession(), game.name()}, LocaleContextHolder.getLocale());
        return new RecipeDetailResponse(recipe.getId(), recipe.getItemName(), recipe.getSlug(),
                recipeUrl(game.slug(), recipe.getId(), recipe.getSlug()), gameAccess.header(game, patches),
                recipe.getProfession(), recipe.getRequiredLevel(), patch == null ? "-" : patch.version(),
                latest != null && latest.id() != recipe.getPatchId(),
                contentMapper.ingredientLines(recipe.getIngredients()),
                markdown.render(recipe.getStepsMd(), STEPS_MAX), author, recipe.getCreatedAt(),
                recipe.getUpdatedAt(), isAuthor, isAuthor || moderator, signedIn && !isAuthor,
                engagementApi.state(signedIn ? viewer.id() : null, TargetType.RECIPE, recipe.getId()), meta);
    }

    public static String recipeUrl(String gameSlug, long id, String slug) {
        return "/games/" + gameSlug + "/recipes/" + id + "-" + slug;
    }
}
