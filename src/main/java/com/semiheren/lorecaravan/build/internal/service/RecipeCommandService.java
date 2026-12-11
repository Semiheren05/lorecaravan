package com.semiheren.lorecaravan.build.internal.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.build.internal.dto.ContentRef;
import com.semiheren.lorecaravan.build.internal.dto.FormOptions;
import com.semiheren.lorecaravan.build.internal.dto.IdOption;
import com.semiheren.lorecaravan.build.internal.dto.RecipeForm;
import com.semiheren.lorecaravan.build.internal.entity.Ingredient;
import com.semiheren.lorecaravan.build.internal.entity.Recipe;
import com.semiheren.lorecaravan.build.internal.exception.ContentValidationException;
import com.semiheren.lorecaravan.build.internal.mapper.ContentMapper;
import com.semiheren.lorecaravan.build.internal.repository.RecipeRepository;
import com.semiheren.lorecaravan.catalog.CatalogApi;
import com.semiheren.lorecaravan.catalog.GameSummary;
import com.semiheren.lorecaravan.catalog.PatchSummary;
import com.semiheren.lorecaravan.shared.error.ForbiddenException;
import com.semiheren.lorecaravan.shared.error.NotFoundException;

/** Write side of recipes: create, edit and soft delete. */
@Service
public class RecipeCommandService {

    private static final Logger log = LoggerFactory.getLogger(RecipeCommandService.class);

    private final RecipeRepository recipeRepository;
    private final CatalogApi catalogApi;
    private final GameAccess gameAccess;
    private final ContentMapper contentMapper;

    public RecipeCommandService(RecipeRepository recipeRepository, CatalogApi catalogApi, GameAccess gameAccess,
            ContentMapper contentMapper) {
        this.recipeRepository = recipeRepository;
        this.catalogApi = catalogApi;
        this.gameAccess = gameAccess;
        this.contentMapper = contentMapper;
    }

    @Transactional(readOnly = true)
    public FormOptions options(String gameSlug) {
        GameSummary game = gameAccess.requireMmoGame(gameSlug);
        List<PatchSummary> patches = catalogApi.patches(game.id());
        return new FormOptions(gameAccess.header(game, patches), List.of(),
                patches.stream().map(p -> new IdOption(p.id(), p.version())).toList(),
                patches.isEmpty() ? null : patches.get(0).id());
    }

    @Transactional(readOnly = true)
    public RecipeForm editForm(String gameSlug, long id, CurrentUser user) {
        GameSummary game = gameAccess.requireMmoGame(gameSlug);
        Recipe recipe = requirePublished(id, game);
        requireAuthor(recipe, user);
        return contentMapper.toForm(recipe);
    }

    @Transactional
    public ContentRef create(String gameSlug, CurrentUser user, RecipeForm form) {
        GameSummary game = gameAccess.requireMmoGame(gameSlug);
        List<Ingredient> ingredients = check(game, form);
        Recipe recipe = new Recipe(game.id(), user.id());
        apply(recipe, form, ingredients);
        Recipe saved = recipeRepository.save(recipe);
        log.info("Recipe created: recipeId={} gameId={} userId={}", saved.getId(), game.id(), user.id());
        return new ContentRef(saved.getId(), RecipeQueryService.recipeUrl(game.slug(), saved.getId(), saved.getSlug()));
    }

    @Transactional
    public ContentRef update(String gameSlug, long id, CurrentUser user, RecipeForm form) {
        GameSummary game = gameAccess.requireMmoGame(gameSlug);
        Recipe recipe = requirePublished(id, game);
        requireAuthor(recipe, user);
        apply(recipe, form, check(game, form));
        log.info("Recipe updated: recipeId={} userId={}", id, user.id());
        return new ContentRef(id, RecipeQueryService.recipeUrl(game.slug(), id, recipe.getSlug()));
    }

    @Transactional
    public void delete(String gameSlug, long id, CurrentUser user) {
        GameSummary game = gameAccess.requireMmoGame(gameSlug);
        Recipe recipe = requirePublished(id, game);
        boolean author = recipe.getAuthorId() != null && recipe.getAuthorId() == user.id();
        if (!author && !user.hasRole("MODERATOR") && !user.hasRole("ADMIN")) {
            throw new ForbiddenException("Not allowed to delete this recipe");
        }
        recipe.delete();
        log.info("Recipe deleted: recipeId={} userId={}", id, user.id());
    }

    private void apply(Recipe recipe, RecipeForm form, List<Ingredient> ingredients) {
        recipe.update(form.getPatchId(), form.getItemName().strip(), Slugs.of(form.getItemName(), 100, "recipe"),
                form.getProfession().strip(), form.getRequiredLevel(), ingredients,
                ContentMapper.clean(form.getStepsMd()));
    }

    private Recipe requirePublished(long id, GameSummary game) {
        return recipeRepository.findPublished(id, game.id())
                .orElseThrow(() -> new NotFoundException("Recipe not found"));
    }

    private static void requireAuthor(Recipe recipe, CurrentUser user) {
        if (recipe.getAuthorId() == null || recipe.getAuthorId() != user.id()) {
            throw new ForbiddenException("Only the author may edit this recipe");
        }
    }

    private List<Ingredient> check(GameSummary game, RecipeForm form) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (catalogApi.patches(game.id()).stream().map(PatchSummary::id)
                .noneMatch(patchId -> patchId.equals(form.getPatchId()))) {
            errors.put("patchId", "validation.build.patch.invalid");
        }
        List<Ingredient> ingredients = List.of();
        try {
            ingredients = contentMapper.toIngredients(form);
        } catch (ContentValidationException e) {
            errors.putAll(e.getErrors());
        }
        if (!errors.isEmpty()) {
            throw new ContentValidationException(errors);
        }
        return ingredients;
    }
}
