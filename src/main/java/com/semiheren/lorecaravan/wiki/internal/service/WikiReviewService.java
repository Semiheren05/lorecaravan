package com.semiheren.lorecaravan.wiki.internal.service;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.account.AccountApi;
import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.catalog.CatalogApi;
import com.semiheren.lorecaravan.catalog.GameSummary;
import com.semiheren.lorecaravan.shared.error.BadRequestException;
import com.semiheren.lorecaravan.shared.error.ForbiddenException;
import com.semiheren.lorecaravan.shared.error.NotFoundException;
import com.semiheren.lorecaravan.shared.web.PageParams;
import com.semiheren.lorecaravan.wiki.WikiRevisionReviewed;
import com.semiheren.lorecaravan.wiki.internal.dto.DiffResult;
import com.semiheren.lorecaravan.wiki.internal.dto.PagedList;
import com.semiheren.lorecaravan.wiki.internal.dto.QueueGameOption;
import com.semiheren.lorecaravan.wiki.internal.dto.QueueItem;
import com.semiheren.lorecaravan.wiki.internal.dto.QueueResponse;
import com.semiheren.lorecaravan.wiki.internal.dto.QueueRow;
import com.semiheren.lorecaravan.wiki.internal.dto.RejectRevisionForm;
import com.semiheren.lorecaravan.wiki.internal.dto.ReviewResponse;
import com.semiheren.lorecaravan.wiki.internal.entity.PageStatus;
import com.semiheren.lorecaravan.wiki.internal.entity.RejectReason;
import com.semiheren.lorecaravan.wiki.internal.entity.RevisionStatus;
import com.semiheren.lorecaravan.wiki.internal.entity.WikiPage;
import com.semiheren.lorecaravan.wiki.internal.entity.WikiRevision;
import com.semiheren.lorecaravan.wiki.internal.exception.WikiException;
import com.semiheren.lorecaravan.wiki.internal.repository.WikiPageRepository;
import com.semiheren.lorecaravan.wiki.internal.repository.WikiRevisionRepository;

/**
 * The approval queue (WIK-03). Only editors, moderators and admins review. Approval and rejection use conditional
 * updates ({@code where status = 'PENDING'}) under the row lock of the page, so a revision is decided exactly once.
 */
@Service
public class WikiReviewService {

    public static final int QUEUE_PAGE_SIZE = 25;

    private static final Logger log = LoggerFactory.getLogger(WikiReviewService.class);

    private final WikiPageRepository pageRepository;
    private final WikiRevisionRepository revisionRepository;
    private final CatalogApi catalogApi;
    private final AccountApi accountApi;
    private final WikiRenderService renderService;
    private final DiffService diffService;
    private final WikiPublisher publisher;
    private final ApplicationEventPublisher events;

    public WikiReviewService(WikiPageRepository pageRepository, WikiRevisionRepository revisionRepository,
            CatalogApi catalogApi, AccountApi accountApi, WikiRenderService renderService, DiffService diffService,
            WikiPublisher publisher, ApplicationEventPublisher events) {
        this.pageRepository = pageRepository;
        this.revisionRepository = revisionRepository;
        this.catalogApi = catalogApi;
        this.accountApi = accountApi;
        this.renderService = renderService;
        this.diffService = diffService;
        this.publisher = publisher;
        this.events = events;
    }

    /**
     * Pending revisions, oldest first. Revisions of games that are not published are left out of the list. The
     * game filter is a game slug; an unknown slug shows everything.
     */
    @Transactional(readOnly = true)
    public QueueResponse queue(CurrentUser reviewer, String gameFilter, String rawPage) {
        requireReviewer(reviewer);
        GameSummary filterGame = gameFilter == null || gameFilter.isBlank() ? null
                : catalogApi.findPublishedGame(gameFilter.strip()).orElse(null);
        int page = PageParams.page(rawPage);
        boolean anyGame = filterGame == null;
        long gameId = anyGame ? 0L : filterGame.id();
        long total = revisionRepository.countQueue(anyGame, gameId);
        List<QueueRow> rows = revisionRepository.queue(anyGame, gameId, PageRequest.of(page, QUEUE_PAGE_SIZE));

        Set<Long> gameIds = new HashSet<>();
        Set<Long> authorIds = new HashSet<>();
        rows.forEach(row -> {
            gameIds.add(row.gameId());
            if (row.authorId() != null) {
                authorIds.add(row.authorId());
            }
        });
        Map<Long, GameSummary> games = catalogApi.findPublishedGames(gameIds);
        Map<Long, String> authors = accountApi.usernamesByIds(authorIds);
        List<QueueItem> items = rows.stream().filter(row -> games.containsKey(row.gameId())).map(row -> {
            GameSummary game = games.get(row.gameId());
            return new QueueItem(row.id(), game.slug(), game.name(), row.pageTitle(), row.pageSlug(),
                    row.authorId() == null ? null : authors.get(row.authorId()), row.summary(), row.createdAt(),
                    row.newPage());
        }).toList();

        List<QueueGameOption> options = catalogApi.findPublishedGames(revisionRepository.gameIdsWithPending())
                .values().stream().map(game -> new QueueGameOption(game.slug(), game.name()))
                .sorted(java.util.Comparator.comparing(QueueGameOption::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
        return new QueueResponse(PagedList.of(items, page, QUEUE_PAGE_SIZE, total), options,
                filterGame == null ? "" : filterGame.slug());
    }

    /** The review page: the proposal rendered, compared with its base and, if the page changed, with the current text. */
    @Transactional(readOnly = true)
    public ReviewResponse review(CurrentUser reviewer, long revisionId) {
        requireReviewer(reviewer);
        WikiRevision revision = revisionRepository.findById(revisionId)
                .orElseThrow(() -> new NotFoundException("Revision not found"));
        WikiPage page = pageRepository.findById(revision.getPageId())
                .filter(p -> p.getStatus() != PageStatus.DELETED)
                .orElseThrow(() -> new NotFoundException("Wiki page not found"));
        GameSummary game = catalogApi.findPublishedGame(page.getGameId())
                .orElseThrow(() -> new NotFoundException("Game not found"));

        boolean newPage = page.getStatus() == PageStatus.PENDING;
        String baseContent = revision.getBaseRevisionId() == null ? ""
                : revisionRepository.findById(revision.getBaseRevisionId()).map(WikiRevision::getContentMd).orElse("");
        DiffResult diffToBase = diffService.diff(baseContent, revision.getContentMd());

        boolean pageChanged = !newPage && page.getCurrentRevisionId() != null
                && !page.getCurrentRevisionId().equals(revision.getBaseRevisionId());
        DiffResult diffToCurrent = null;
        if (pageChanged) {
            String current = revisionRepository.findById(page.getCurrentRevisionId())
                    .map(WikiRevision::getContentMd).orElse("");
            diffToCurrent = diffService.diff(current, revision.getContentMd());
        }
        String author = revision.getAuthorId() == null ? null
                : accountApi.usernamesByIds(List.of(revision.getAuthorId())).get(revision.getAuthorId());
        WikiRenderService.Rendered rendered = renderService.render(game.id(), game.slug(), revision.getContentMd());
        boolean own = revision.getAuthorId() != null && revision.getAuthorId() == reviewer.id();
        return new ReviewResponse(WikiAccess.header(game), revision.getId(), page.getSlug(), page.getTitle(),
                revision.getTitle(), newPage, author, revision.getSummary(), revision.getCreatedAt(),
                revision.getStatus().name(), revision.getReviewNote(),
                revision.getRejectReason() == null ? null : revision.getRejectReason().name(), rendered.html(),
                diffToBase, pageChanged, diffToCurrent,
                revision.getStatus() == RevisionStatus.PENDING && !own
                        && (!page.isLocked() || WikiAccess.isModerator(reviewer)),
                revision.getVersion());
    }

    /**
     * Approves a pending revision: it becomes the current one, the author earns reputation and the event is
     * published. {@code version} is the version of the revision the reviewer looked at; when the author changed the
     * revision in the meantime the approval is refused.
     *
     * @throws WikiException {@code wiki.error.reviewed} when somebody decided already, {@code wiki.error.changed}
     *                       when the revision changed since the reviewer opened it
     */
    @Transactional
    public void approve(CurrentUser reviewer, long revisionId, Integer version) {
        requireReviewer(reviewer);
        // the revision is read only after the page lock is held, so the text that is approved is the text that is
        // checked here (edits of a page hold the same lock)
        WikiPage page = lockPageOf(revisionId);
        WikiRevision revision = revisionRepository.findById(revisionId)
                .orElseThrow(() -> new NotFoundException("Revision not found"));
        if (revision.getAuthorId() != null && revision.getAuthorId() == reviewer.id()) {
            throw new ForbiddenException("You cannot approve your own edit");
        }
        if (page.getStatus() == PageStatus.DELETED) {
            throw new WikiException("wiki.error.page.deleted");
        }
        requireDecidable(page, reviewer);
        GameSummary game = catalogApi.findPublishedGame(page.getGameId())
                .orElseThrow(() -> new NotFoundException("Game not found"));
        requireSameVersion(revision, version);
        if (revisionRepository.approveIfPending(revisionId, revision.getVersion(), reviewer.id(),
                Instant.now()) == 0) {
            log.info("Wiki revision already reviewed: revisionId={} userId={}", revisionId, reviewer.id());
            throw new WikiException("wiki.error.reviewed");
        }
        // the bulk update cleared the persistence context: publish fresh copies of page and revision
        long pageId = page.getId();
        page = pageRepository.findById(pageId).orElseThrow(() -> new NotFoundException("Wiki page not found"));
        revision = revisionRepository.findById(revisionId)
                .orElseThrow(() -> new NotFoundException("Revision not found"));
        publisher.publish(page, revision, true);
        log.info("Wiki revision approved: revisionId={} pageId={} reviewerId={}", revisionId, pageId,
                reviewer.id());
        events.publishEvent(new WikiRevisionReviewed(revisionId, pageId, page.getGameId(),
                revision.getTitle(), WikiEditService.pageUrl(game.slug(), page.getSlug()), revision.getAuthorId(),
                reviewer.id(), true, null, null));
    }

    /** Rejects a pending revision; the first revision of a new page takes the page down with it. */
    @Transactional
    public void reject(CurrentUser reviewer, long revisionId, RejectRevisionForm form, Integer version) {
        requireReviewer(reviewer);
        RejectReason reason = RejectReason.parse(form.rejectReason())
                .orElseThrow(() -> new BadRequestException("Unknown reject reason"));
        String note = form.reviewNote() == null || form.reviewNote().isBlank() ? null : form.reviewNote().strip();
        WikiPage page = lockPageOf(revisionId);
        WikiRevision revision = revisionRepository.findById(revisionId)
                .orElseThrow(() -> new NotFoundException("Revision not found"));
        if (page.getStatus() == PageStatus.DELETED) {
            throw new WikiException("wiki.error.page.deleted");
        }
        requireDecidable(page, reviewer);
        GameSummary game = catalogApi.findPublishedGame(page.getGameId())
                .orElseThrow(() -> new NotFoundException("Game not found"));
        requireSameVersion(revision, version);
        if (revisionRepository.rejectIfPending(revisionId, revision.getVersion(), reviewer.id(), reason, note,
                Instant.now()) == 0) {
            log.info("Wiki revision already reviewed: revisionId={} userId={}", revisionId, reviewer.id());
            throw new WikiException("wiki.error.reviewed");
        }
        long pageId = page.getId();
        page = pageRepository.findById(pageId).orElseThrow(() -> new NotFoundException("Wiki page not found"));
        if (page.getStatus() == PageStatus.PENDING) {
            publisher.takeDown(page, reviewer.id());
        }
        if (reason == RejectReason.COPIED_CONTENT) {
            log.warn("Wiki revision rejected as copied content: revisionId={} authorId={} reviewerId={}", revisionId,
                    revision.getAuthorId(), reviewer.id());
        } else {
            log.info("Wiki revision rejected: revisionId={} reason={} reviewerId={}", revisionId, reason,
                    reviewer.id());
        }
        events.publishEvent(new WikiRevisionReviewed(revisionId, pageId, page.getGameId(),
                revision.getTitle(), WikiEditService.pageUrl(game.slug(), page.getSlug()), revision.getAuthorId(),
                reviewer.id(), false, reason.name(), note));
    }

    /** Locks the page of the revision (the revision itself is read afterwards, under the lock). */
    private WikiPage lockPageOf(long revisionId) {
        Long pageId = revisionRepository.findPageId(revisionId)
                .orElseThrow(() -> new NotFoundException("Revision not found"));
        return pageRepository.findByIdForUpdate(pageId)
                .orElseThrow(() -> new NotFoundException("Wiki page not found"));
    }

    /** Locked pages are decided by moderators and admins only (same rule as editing them). */
    private static void requireDecidable(WikiPage page, CurrentUser reviewer) {
        if (page.isLocked() && !WikiAccess.isModerator(reviewer)) {
            throw new ForbiddenException("This page is locked");
        }
    }

    private static void requireSameVersion(WikiRevision revision, Integer version) {
        if (revision.getStatus() == RevisionStatus.PENDING && (version == null || version != revision.getVersion())) {
            throw new WikiException("wiki.error.changed");
        }
    }

    private static void requireReviewer(CurrentUser user) {
        if (!WikiAccess.isReviewer(user)) {
            throw new ForbiddenException("Only editors may review wiki edits");
        }
    }
}
