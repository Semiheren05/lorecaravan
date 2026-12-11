package com.semiheren.lorecaravan.wiki.internal.service;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.account.AccountApi;
import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.catalog.GameSummary;
import com.semiheren.lorecaravan.shared.error.BadRequestException;
import com.semiheren.lorecaravan.shared.error.NotFoundException;
import com.semiheren.lorecaravan.shared.text.SearchText;
import com.semiheren.lorecaravan.shared.web.PageParams;
import com.semiheren.lorecaravan.wiki.internal.dto.CategoryPageResponse;
import com.semiheren.lorecaravan.wiki.internal.dto.DiffResponse;
import com.semiheren.lorecaravan.wiki.internal.dto.HistoryItem;
import com.semiheren.lorecaravan.wiki.internal.dto.HistoryResponse;
import com.semiheren.lorecaravan.wiki.internal.dto.HistoryRow;
import com.semiheren.lorecaravan.wiki.internal.dto.PageRow;
import com.semiheren.lorecaravan.wiki.internal.dto.PagedList;
import com.semiheren.lorecaravan.wiki.internal.dto.RevisionInfo;
import com.semiheren.lorecaravan.wiki.internal.dto.RevisionResponse;
import com.semiheren.lorecaravan.wiki.internal.dto.WikiIndexResponse;
import com.semiheren.lorecaravan.wiki.internal.dto.WikiPageResponse;
import com.semiheren.lorecaravan.wiki.internal.entity.PageStatus;
import com.semiheren.lorecaravan.wiki.internal.entity.RevisionStatus;
import com.semiheren.lorecaravan.wiki.internal.entity.WikiPage;
import com.semiheren.lorecaravan.wiki.internal.entity.WikiRevision;
import com.semiheren.lorecaravan.wiki.internal.repository.WikiPageRepository;
import com.semiheren.lorecaravan.wiki.internal.repository.WikiRevisionRepository;

/** Read side of the wiki: home, categories, pages, history, single revisions and diffs. */
@Service
public class WikiQueryService {

    public static final int PAGE_SIZE = 50;
    public static final int HISTORY_PAGE_SIZE = 30;
    static final int MAX_CATEGORIES = 100;
    static final int MAX_QUERY = 100;

    private final WikiPageRepository pageRepository;
    private final WikiRevisionRepository revisionRepository;
    private final WikiAccess access;
    private final WikiRenderService renderService;
    private final DiffService diffService;
    private final AccountApi accountApi;

    public WikiQueryService(WikiPageRepository pageRepository, WikiRevisionRepository revisionRepository,
            WikiAccess access, WikiRenderService renderService, DiffService diffService, AccountApi accountApi) {
        this.pageRepository = pageRepository;
        this.revisionRepository = revisionRepository;
        this.access = access;
        this.renderService = renderService;
        this.diffService = diffService;
        this.accountApi = accountApi;
    }

    @Transactional(readOnly = true)
    public WikiIndexResponse index(String gameSlug, String rawQuery, String rawPage) {
        GameSummary game = access.requireGame(gameSlug);
        String query = SearchText.clean(rawQuery, MAX_QUERY);
        String pattern = likePattern(query);
        int page = PageParams.page(rawPage);
        long total = pageRepository.countPublished(game.id(), pattern);
        List<PageRow> rows = pageRepository.listPublished(game.id(), pattern, PageRequest.of(page, PAGE_SIZE));
        return new WikiIndexResponse(WikiAccess.header(game), PagedList.of(rows, page, PAGE_SIZE, total), query,
                pageRepository.categories(game.id(), PageRequest.of(0, MAX_CATEGORIES)));
    }

    @Transactional(readOnly = true)
    public CategoryPageResponse category(String gameSlug, String categorySlug, String rawPage) {
        GameSummary game = access.requireGame(gameSlug);
        List<String> names = pageRepository.categoryNames(game.id(), categorySlug, PageRequest.of(0, 1));
        if (names.isEmpty()) {
            throw new NotFoundException("Category not found");
        }
        int page = PageParams.page(rawPage);
        long total = pageRepository.countInCategory(game.id(), categorySlug);
        List<PageRow> rows = pageRepository.listInCategory(game.id(), categorySlug, PageRequest.of(page, PAGE_SIZE));
        return new CategoryPageResponse(WikiAccess.header(game), categorySlug, names.get(0),
                PagedList.of(rows, page, PAGE_SIZE, total));
    }

    @Transactional(readOnly = true)
    public WikiPageResponse page(String gameSlug, String pageSlug, CurrentUser viewer) {
        GameSummary game = access.requireGame(gameSlug);
        WikiPage page = access.requireVisiblePage(game, pageSlug, viewer);
        boolean awaiting = page.getStatus() == PageStatus.PENDING;
        WikiRevision revision = awaiting
                ? revisionRepository.findFirstByPageIdAndStatusOrderByIdAsc(page.getId(), RevisionStatus.PENDING)
                        .orElseThrow(() -> new NotFoundException("Wiki page not found"))
                : page.getCurrentRevisionId() == null ? null
                        : revisionRepository.findById(page.getCurrentRevisionId()).orElse(null);
        if (revision == null) {
            throw new NotFoundException("Wiki page has no content");
        }
        WikiRenderService.Rendered rendered = renderService.render(game.id(), game.slug(), revision.getContentMd());
        String editor = revision.getAuthorId() == null ? null
                : accountApi.usernamesByIds(List.of(revision.getAuthorId())).get(revision.getAuthorId());
        boolean moderator = WikiAccess.isModerator(viewer);
        boolean hasPendingEdit = !awaiting && viewer != null && revisionRepository
                .findFirstByPageIdAndAuthorIdAndStatusOrderByIdDesc(page.getId(), viewer.id(),
                        RevisionStatus.PENDING).isPresent();
        boolean canEdit = !page.isLocked() || moderator;
        return new WikiPageResponse(WikiAccess.header(game), page.getSlug(), awaiting ? revision.getTitle()
                : page.getTitle(), rendered.html(), rendered.categories(), editor, revision.getCreatedAt(),
                page.isLocked(), awaiting, canEdit, moderator, hasPendingEdit, revision.getId());
    }

    @Transactional(readOnly = true)
    public HistoryResponse history(String gameSlug, String pageSlug, CurrentUser viewer, String rawPage) {
        GameSummary game = access.requireGame(gameSlug);
        WikiPage page = access.requireVisiblePage(game, pageSlug, viewer);
        boolean reviewer = WikiAccess.isReviewer(viewer);
        long viewerId = WikiAccess.viewerId(viewer);
        int pageNo = PageParams.page(rawPage);
        long total = revisionRepository.countHistory(page.getId(), reviewer, viewerId);
        List<HistoryRow> rows = revisionRepository.history(page.getId(), reviewer, viewerId,
                PageRequest.of(pageNo, HISTORY_PAGE_SIZE));
        Set<Long> authorIds = new HashSet<>();
        rows.forEach(row -> {
            if (row.authorId() != null) {
                authorIds.add(row.authorId());
            }
        });
        Map<Long, String> names = accountApi.usernamesByIds(authorIds);
        Long beforeLast = rows.isEmpty() ? null
                : revisionRepository.previousVisibleId(page.getId(), rows.get(rows.size() - 1).id(), reviewer,
                        viewerId);
        boolean canRevert = WikiAccess.isReviewer(viewer) && (!page.isLocked() || WikiAccess.isModerator(viewer))
                && page.getStatus() == PageStatus.PUBLISHED;
        List<HistoryItem> items = new java.util.ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            HistoryRow row = rows.get(i);
            Long previous = i + 1 < rows.size() ? rows.get(i + 1).id() : beforeLast;
            boolean current = row.id().equals(page.getCurrentRevisionId());
            items.add(new HistoryItem(row.id(), row.status().name(),
                    row.authorId() == null ? null : names.get(row.authorId()), row.summary(), row.createdAt(),
                    current, previous, canRevert && !current && row.status() == RevisionStatus.APPROVED));
        }
        return new HistoryResponse(WikiAccess.header(game), page.getSlug(), page.getTitle(),
                PagedList.of(items, pageNo, HISTORY_PAGE_SIZE, total));
    }

    @Transactional(readOnly = true)
    public RevisionResponse revision(String gameSlug, String pageSlug, long revisionId, CurrentUser viewer) {
        GameSummary game = access.requireGame(gameSlug);
        WikiPage page = access.requireVisiblePage(game, pageSlug, viewer);
        WikiRevision revision = access.requireVisibleRevision(page, revisionId, viewer);
        WikiRenderService.Rendered rendered = renderService.render(game.id(), game.slug(), revision.getContentMd());
        String author = revision.getAuthorId() == null ? null
                : accountApi.usernamesByIds(List.of(revision.getAuthorId())).get(revision.getAuthorId());
        boolean current = revision.getId().equals(page.getCurrentRevisionId());
        boolean canRevert = WikiAccess.isReviewer(viewer) && !current && page.getStatus() == PageStatus.PUBLISHED
                && revision.getStatus() == RevisionStatus.APPROVED
                && (!page.isLocked() || WikiAccess.isModerator(viewer));
        return new RevisionResponse(WikiAccess.header(game), page.getSlug(), page.getTitle(), revision.getId(),
                revision.getTitle(), rendered.html(), rendered.categories(), author, revision.getSummary(),
                revision.getCreatedAt(), revision.getStatus().name(), current, canRevert);
    }

    /** Compares two revisions of the same page; ids that are not numbers are a 400, foreign or hidden ones a 404. */
    @Transactional(readOnly = true)
    public DiffResponse diff(String gameSlug, String pageSlug, String rawFrom, String rawTo, CurrentUser viewer) {
        GameSummary game = access.requireGame(gameSlug);
        WikiPage page = access.requireVisiblePage(game, pageSlug, viewer);
        WikiRevision from = access.requireVisibleRevision(page, parseId(rawFrom), viewer);
        WikiRevision to = access.requireVisibleRevision(page, parseId(rawTo), viewer);
        Map<Long, String> names = authorNames(from, to);
        return new DiffResponse(WikiAccess.header(game), page.getSlug(), page.getTitle(), info(from, names),
                info(to, names), diffService.diff(from.getContentMd(), to.getContentMd()));
    }

    /** Preview of the edit form: the same rendering as the page (wiki links and categories included). */
    @Transactional(readOnly = true)
    public String preview(String gameSlug, String source) {
        GameSummary game = access.requireGame(gameSlug);
        String text = source == null ? "" : source;
        if (text.length() > com.semiheren.lorecaravan.wiki.internal.dto.WikiEditForm.CONTENT_MAX) {
            text = text.substring(0, com.semiheren.lorecaravan.wiki.internal.dto.WikiEditForm.CONTENT_MAX);
        }
        return renderService.render(game.id(), game.slug(), text).html();
    }

    private Map<Long, String> authorNames(WikiRevision... revisions) {
        Set<Long> ids = new HashSet<>();
        for (WikiRevision revision : revisions) {
            if (revision.getAuthorId() != null) {
                ids.add(revision.getAuthorId());
            }
        }
        return accountApi.usernamesByIds(ids);
    }

    static RevisionInfo info(WikiRevision revision, Map<Long, String> names) {
        return new RevisionInfo(revision.getId(), revision.getTitle(),
                revision.getAuthorId() == null ? null : names.get(revision.getAuthorId()), revision.getSummary(),
                revision.getCreatedAt(), revision.getStatus().name());
    }

    private static long parseId(String raw) {
        try {
            return Long.parseLong(raw == null ? "" : raw.trim());
        } catch (NumberFormatException e) {
            throw new BadRequestException("Invalid revision id");
        }
    }

    /** {@code %text%} for a LIKE query (lower case, with the characters % _ and ! escaped by !). */
    static String likePattern(String query) {
        return SearchText.likePattern(query);
    }
}
