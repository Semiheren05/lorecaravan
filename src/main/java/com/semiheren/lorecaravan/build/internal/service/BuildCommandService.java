package com.semiheren.lorecaravan.build.internal.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.build.internal.dto.BuildForm;
import com.semiheren.lorecaravan.build.internal.dto.ContentRef;
import com.semiheren.lorecaravan.build.internal.dto.FormOptions;
import com.semiheren.lorecaravan.build.internal.dto.IdOption;
import com.semiheren.lorecaravan.build.internal.entity.Build;
import com.semiheren.lorecaravan.build.internal.entity.BuildContent;
import com.semiheren.lorecaravan.build.internal.entity.Playstyle;
import com.semiheren.lorecaravan.build.internal.exception.ContentValidationException;
import com.semiheren.lorecaravan.build.internal.mapper.ContentMapper;
import com.semiheren.lorecaravan.build.internal.repository.BuildRepository;
import com.semiheren.lorecaravan.catalog.CatalogApi;
import com.semiheren.lorecaravan.catalog.GameClassSummary;
import com.semiheren.lorecaravan.catalog.GameSummary;
import com.semiheren.lorecaravan.catalog.PatchSummary;
import com.semiheren.lorecaravan.shared.error.ForbiddenException;
import com.semiheren.lorecaravan.shared.error.NotFoundException;

/** Write side of builds: create, edit, soft delete and the "outdated" mark. */
@Service
public class BuildCommandService {

    private static final Logger log = LoggerFactory.getLogger(BuildCommandService.class);

    private final BuildRepository buildRepository;
    private final CatalogApi catalogApi;
    private final GameAccess gameAccess;
    private final ContentMapper contentMapper;

    public BuildCommandService(BuildRepository buildRepository, CatalogApi catalogApi, GameAccess gameAccess,
            ContentMapper contentMapper) {
        this.buildRepository = buildRepository;
        this.catalogApi = catalogApi;
        this.gameAccess = gameAccess;
        this.contentMapper = contentMapper;
    }

    /** Select options of the form; the newest patch is the default. */
    @Transactional(readOnly = true)
    public FormOptions options(String gameSlug) {
        GameSummary game = gameAccess.requireMmoGame(gameSlug);
        List<PatchSummary> patches = catalogApi.patches(game.id());
        List<IdOption> classes = catalogApi.classes(game.id()).stream()
                .map(c -> new IdOption(c.id(), c.name())).toList();
        List<IdOption> patchOptions = patches.stream().map(p -> new IdOption(p.id(), p.version())).toList();
        return new FormOptions(gameAccess.header(game, patches), classes, patchOptions,
                patches.isEmpty() ? null : patches.get(0).id());
    }

    /** The stored values of a build for the edit form (author only). */
    @Transactional(readOnly = true)
    public BuildForm editForm(String gameSlug, long id, CurrentUser user) {
        GameSummary game = gameAccess.requireMmoGame(gameSlug);
        Build build = requirePublished(id, game);
        requireAuthor(build, user);
        return contentMapper.toForm(build);
    }

    @Transactional
    public ContentRef create(String gameSlug, CurrentUser user, BuildForm form) {
        GameSummary game = gameAccess.requireMmoGame(gameSlug);
        Checked checked = check(game, form);
        Build build = new Build(game.id(), user.id());
        build.update(form.getPatchId(), form.getClassId(), form.getTitle().strip(),
                Slugs.of(form.getTitle(), 100, "build"), checked.playstyle(), ContentMapper.blankToNull(form.getSummary()),
                checked.content(), ContentMapper.clean(form.getDescriptionMd()));
        Build saved = buildRepository.save(build);
        log.info("Build created: buildId={} gameId={} userId={}", saved.getId(), game.id(), user.id());
        return new ContentRef(saved.getId(), BuildQueryService.buildUrl(game.slug(), saved.getId(), saved.getSlug()));
    }

    @Transactional
    public ContentRef update(String gameSlug, long id, CurrentUser user, BuildForm form) {
        GameSummary game = gameAccess.requireMmoGame(gameSlug);
        Build build = requirePublished(id, game);
        requireAuthor(build, user);
        Checked checked = check(game, form);
        build.update(form.getPatchId(), form.getClassId(), form.getTitle().strip(),
                Slugs.of(form.getTitle(), 100, "build"), checked.playstyle(), ContentMapper.blankToNull(form.getSummary()),
                checked.content(), ContentMapper.clean(form.getDescriptionMd()));
        log.info("Build updated: buildId={} userId={}", id, user.id());
        return new ContentRef(id, BuildQueryService.buildUrl(game.slug(), id, build.getSlug()));
    }

    /** Soft delete: the author, moderators and admins may do it. */
    @Transactional
    public void delete(String gameSlug, long id, CurrentUser user) {
        GameSummary game = gameAccess.requireMmoGame(gameSlug);
        Build build = requirePublished(id, game);
        boolean author = build.getAuthorId() != null && build.getAuthorId() == user.id();
        if (!author && !user.hasRole("MODERATOR") && !user.hasRole("ADMIN")) {
            throw new ForbiddenException("Not allowed to delete this build");
        }
        build.delete();
        log.info("Build deleted: buildId={} userId={}", id, user.id());
    }

    /** Editors, moderators and admins mark builds as outdated or current again. */
    @Transactional
    public ContentRef setOutdated(String gameSlug, long id, CurrentUser user, boolean outdated) {
        if (!user.hasRole("EDITOR") && !user.hasRole("MODERATOR") && !user.hasRole("ADMIN")) {
            throw new ForbiddenException("Only editors may mark builds as outdated");
        }
        GameSummary game = gameAccess.requireMmoGame(gameSlug);
        Build build = requirePublished(id, game);
        if (outdated) {
            build.markOutdated(user.id());
        } else {
            build.markCurrent();
        }
        log.info("Build outdated mark: buildId={} outdated={} userId={}", id, outdated, user.id());
        return new ContentRef(id, BuildQueryService.buildUrl(game.slug(), id, build.getSlug()));
    }

    private Build requirePublished(long id, GameSummary game) {
        return buildRepository.findPublished(id, game.id())
                .orElseThrow(() -> new NotFoundException("Build not found"));
    }

    private static void requireAuthor(Build build, CurrentUser user) {
        if (build.getAuthorId() == null || build.getAuthorId() != user.id()) {
            throw new ForbiddenException("Only the author may edit this build");
        }
    }

    /** Validates the rules bean validation cannot express: class and patch belong to the game, rows are valid. */
    private Checked check(GameSummary game, BuildForm form) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (catalogApi.classes(game.id()).stream().map(GameClassSummary::id)
                .noneMatch(classId -> classId.equals(form.getClassId()))) {
            errors.put("classId", "validation.build.class.invalid");
        }
        if (catalogApi.patches(game.id()).stream().map(PatchSummary::id)
                .noneMatch(patchId -> patchId.equals(form.getPatchId()))) {
            errors.put("patchId", "validation.build.patch.invalid");
        }
        BuildContent content = null;
        try {
            content = contentMapper.toContent(form);
        } catch (ContentValidationException e) {
            errors.putAll(e.getErrors());
        }
        if (!errors.isEmpty()) {
            throw new ContentValidationException(errors);
        }
        return new Checked(Playstyle.parse(form.getPlaystyle()).orElseThrow(), content);
    }

    private record Checked(Playstyle playstyle, BuildContent content) {
    }
}
