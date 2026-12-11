package com.semiheren.lorecaravan.wiki.internal.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.catalog.GameSummary;
import com.semiheren.lorecaravan.shared.error.BadRequestException;
import com.semiheren.lorecaravan.shared.error.ForbiddenException;
import com.semiheren.lorecaravan.shared.error.NotFoundException;
import com.semiheren.lorecaravan.shared.text.Slugify;
import com.semiheren.lorecaravan.wiki.internal.dto.EditFormView;
import com.semiheren.lorecaravan.wiki.internal.dto.SubmitResult;
import com.semiheren.lorecaravan.wiki.internal.dto.WikiEditForm;
import com.semiheren.lorecaravan.wiki.internal.entity.PageStatus;
import com.semiheren.lorecaravan.wiki.internal.entity.RevisionStatus;
import com.semiheren.lorecaravan.wiki.internal.entity.WikiPage;
import com.semiheren.lorecaravan.wiki.internal.entity.WikiRevision;
import com.semiheren.lorecaravan.wiki.internal.exception.WikiException;
import com.semiheren.lorecaravan.wiki.internal.exception.WikiValidationException;
import com.semiheren.lorecaravan.wiki.internal.markup.WikiMarkup;
import com.semiheren.lorecaravan.wiki.internal.repository.WikiPageRepository;
import com.semiheren.lorecaravan.wiki.internal.repository.WikiRevisionRepository;

/**
 * Write side of the wiki: new pages, edits, revert, lock and delete.
 *
 * <p>Rules: members' revisions wait for review (PENDING); editors, moderators and admins publish directly. A member
 * with a pending edit on a page changes that edit in place instead of adding a second one. Every change of a page
 * runs under a row lock of the page.
 */
@Service
public class WikiEditService {

    public static final int MAX_PENDING_PER_DAY = 30;

    public static final int MAX_REPLACEMENTS_PER_DAY = 60;

    /** Page slugs that would collide with fixed routes below /games/{slug}/wiki. */
    static final Set<String> RESERVED_SLUGS = Set.of("new", "preview", "category");

    private static final Logger log = LoggerFactory.getLogger(WikiEditService.class);

    private final WikiPageRepository pageRepository;
    private final WikiRevisionRepository revisionRepository;
    private final WikiAccess access;
    private final WikiPublisher publisher;

    public WikiEditService(WikiPageRepository pageRepository, WikiRevisionRepository revisionRepository,
            WikiAccess access, WikiPublisher publisher) {
        this.pageRepository = pageRepository;
        this.revisionRepository = revisionRepository;
        this.access = access;
        this.publisher = publisher;
    }

    /** Site-relative URL of a wiki page. */
    public static String pageUrl(String gameSlug, String pageSlug) {
        return "/games/" + gameSlug + "/wiki/" + pageSlug;
    }

    // ---- forms ----

    /** The empty form of a new page; {@code existingPageSlug} is set when a page with this title exists already. */
    @Transactional(readOnly = true)
    public EditFormView newForm(String gameSlug, String titleParam, CurrentUser user) {
        GameSummary game = access.requireGame(gameSlug);
        String title = normalizeTitle(titleParam);
        if (title.length() > WikiEditForm.TITLE_MAX) {
            title = title.substring(0, WikiEditForm.TITLE_MAX).strip();
        }
        String existing = null;
        String slug = Slugify.slugify(title, WikiMarkup.SLUG_MAX);
        if (!slug.isEmpty()) {
            existing = access.findVisiblePage(game, slug, user).map(WikiPage::getSlug).orElse(null);
        }
        WikiEditForm form = new WikiEditForm();
        form.setTitle(title);
        form.setContentMd("");
        return new EditFormView(WikiAccess.header(game), null, null, form, false, WikiAccess.isReviewer(user),
                existing);
    }

    /** The edit form filled with the current content (or the member's own pending edit). */
    @Transactional(readOnly = true)
    public EditFormView editForm(String gameSlug, String pageSlug, CurrentUser user) {
        GameSummary game = access.requireGame(gameSlug);
        WikiPage page = access.requireVisiblePage(game, pageSlug, user);
        requireEditable(page, user);
        Optional<WikiRevision> own = ownPending(page, user);
        WikiRevision source;
        boolean ownPending = false;
        if (page.getStatus() == PageStatus.PENDING) {
            source = own.orElseThrow(() -> new ForbiddenException("This page is awaiting review"));
            ownPending = true;
        } else if (!WikiAccess.isReviewer(user) && own.isPresent()) {
            source = own.get();
            ownPending = true;
        } else {
            source = currentRevision(page);
        }
        WikiEditForm form = new WikiEditForm();
        form.setTitle(source.getTitle());
        form.setContentMd(source.getContentMd());
        form.setBaseRevisionId(ownPending ? source.getBaseRevisionId() : source.getId());
        return new EditFormView(WikiAccess.header(game), page.getSlug(), page.getTitle(), form, ownPending,
                WikiAccess.isReviewer(user), null);
    }

    /** Header and page title for re-displaying the edit form after a validation error. */
    @Transactional(readOnly = true)
    public EditFormView redisplay(String gameSlug, String pageSlug, CurrentUser user, WikiEditForm form) {
        GameSummary game = access.requireGame(gameSlug);
        if (pageSlug == null) {
            return new EditFormView(WikiAccess.header(game), null, null, form, false, WikiAccess.isReviewer(user),
                    null);
        }
        WikiPage page = access.requireVisiblePage(game, pageSlug, user);
        boolean ownPending = ownPending(page, user).isPresent() && !WikiAccess.isReviewer(user);
        return new EditFormView(WikiAccess.header(game), page.getSlug(), page.getTitle(), form, ownPending,
                WikiAccess.isReviewer(user), null);
    }

    // ---- create / edit ----

    @Transactional
    public SubmitResult create(String gameSlug, CurrentUser user, WikiEditForm form) {
        GameSummary game = access.requireGame(gameSlug);
        String title = normalizeTitle(form.getTitle());
        String slug = Slugify.slugify(title, WikiMarkup.SLUG_MAX);
        if (title.isEmpty() || slug.isEmpty() || RESERVED_SLUGS.contains(slug)) {
            throw new WikiValidationException("title", "validation.wiki.title.invalid");
        }
        boolean reviewer = WikiAccess.isReviewer(user);
        WikiPage page = pageRepository.findByGameAndSlugForUpdate(game.id(), slug).orElse(null);
        if (page != null && page.getStatus() == PageStatus.PUBLISHED) {
            throw new WikiValidationException("title", "validation.wiki.title.exists");
        }
        if (page != null && page.getStatus() == PageStatus.PENDING) {
            throw new WikiValidationException("title", "validation.wiki.title.pending");
        }
        if (!reviewer) {
            requireBelowPendingLimit(user);
        }
        PageStatus status = reviewer ? PageStatus.PUBLISHED : PageStatus.PENDING;
        try {
            // a deleted page of this slug stays as it is (with its history); the new page is a new row
            page = pageRepository.saveAndFlush(new WikiPage(game.id(), slug, title, status));
        } catch (DataIntegrityViolationException e) {
            // two people created the same title at the same moment
            throw new WikiValidationException("title", "validation.wiki.title.exists");
        }
        WikiRevision revision = new WikiRevision(page.getId(), user.id(), null, title,
                normalizeContent(form.getContentMd()), blankToNull(form.getSummary()));
        if (reviewer) {
            revision.approveOnCreate(user.id());
        }
        revision = revisionRepository.save(revision);
        if (reviewer) {
            publisher.publish(page, revision, false);
        }
        log.info("Wiki page created: pageId={} revisionId={} userId={} published={}", page.getId(),
                revision.getId(), user.id(), reviewer);
        return new SubmitResult(pageUrl(game.slug(), slug), reviewer);
    }

    @Transactional
    public SubmitResult edit(String gameSlug, String pageSlug, CurrentUser user, WikiEditForm form) {
        GameSummary game = access.requireGame(gameSlug);
        WikiPage page = pageRepository.findByGameAndSlugForUpdate(game.id(), pageSlug)
                .filter(p -> p.getStatus() != PageStatus.DELETED)
                .orElseThrow(() -> new NotFoundException("Wiki page not found"));
        if (!access.isVisible(page, user)) {
            throw new NotFoundException("Wiki page not found");
        }
        requireEditable(page, user);
        boolean reviewer = WikiAccess.isReviewer(user);
        String title = normalizeTitle(form.getTitle());
        String content = normalizeContent(form.getContentMd());
        String summary = blankToNull(form.getSummary());
        if (title.isEmpty()) {
            throw new WikiValidationException("title", "validation.required");
        }
        String url = pageUrl(game.slug(), page.getSlug());
        Optional<WikiRevision> own = ownPending(page, user);

        if (page.getStatus() == PageStatus.PENDING) {
            // a new page that was not approved yet: only its author changes it, in place
            WikiRevision pending = own.orElseThrow(() -> new ForbiddenException("This page is awaiting review"));
            replacePending(pending, title, content, summary);
            return new SubmitResult(url, false);
        }

        WikiRevision current = currentRevision(page);
        if (title.equals(current.getTitle()) && content.equals(normalizeContent(current.getContentMd()))) {
            throw new WikiValidationException("contentMd", "validation.wiki.unchanged");
        }
        if (reviewer) {
            Long base = form.getBaseRevisionId();
            if (base != null && !base.equals(current.getId())) {
                throw new WikiValidationException("contentMd", "validation.wiki.conflict");
            }
            WikiRevision revision = new WikiRevision(page.getId(), user.id(), current.getId(), title, content,
                    summary);
            revision.approveOnCreate(user.id());
            revision = revisionRepository.save(revision);
            publisher.publish(page, revision, false);
            log.info("Wiki page edited and published: pageId={} revisionId={} userId={}", page.getId(),
                    revision.getId(), user.id());
            return new SubmitResult(url, true);
        }
        if (own.isPresent()) {
            replacePending(own.get(), title, content, summary);
            return new SubmitResult(url, false);
        }
        requireBelowPendingLimit(user);
        WikiRevision revision = revisionRepository.save(new WikiRevision(page.getId(), user.id(),
                baseFor(page, form.getBaseRevisionId(), current), title, content, summary));
        log.info("Wiki edit submitted for review: pageId={} revisionId={} userId={}", page.getId(),
                revision.getId(), user.id());
        return new SubmitResult(url, false);
    }

    // ---- revert, lock, delete ----

    /** Restores the content of an old approved revision as a new approved revision (no reputation). */
    @Transactional
    public SubmitResult revert(String gameSlug, String pageSlug, long revisionId, CurrentUser user) {
        if (!WikiAccess.isReviewer(user)) {
            throw new ForbiddenException("Only editors may revert pages");
        }
        GameSummary game = access.requireGame(gameSlug);
        WikiPage page = lockedPublishedPage(game, pageSlug);
        requireEditable(page, user);
        WikiRevision target = revisionRepository.findByIdAndPageId(revisionId, page.getId())
                .orElseThrow(() -> new NotFoundException("Revision not found"));
        if (target.getStatus() != RevisionStatus.APPROVED) {
            throw new BadRequestException("Only approved revisions can be restored");
        }
        WikiRevision current = currentRevision(page);
        if (target.getTitle().equals(current.getTitle())
                && normalizeContent(target.getContentMd()).equals(normalizeContent(current.getContentMd()))) {
            throw new WikiException("wiki.error.revert.current");
        }
        WikiRevision revision = new WikiRevision(page.getId(), user.id(), current.getId(), target.getTitle(),
                normalizeContent(target.getContentMd()), "Reverted to revision #" + target.getId());
        revision.approveOnCreate(user.id());
        revision = revisionRepository.save(revision);
        publisher.publish(page, revision, false);
        log.info("Wiki page reverted: pageId={} toRevisionId={} newRevisionId={} userId={}", page.getId(),
                target.getId(), revision.getId(), user.id());
        return new SubmitResult(pageUrl(game.slug(), page.getSlug()), true);
    }

    @Transactional
    public String setLocked(String gameSlug, String pageSlug, boolean locked, CurrentUser user) {
        requireModerator(user);
        GameSummary game = access.requireGame(gameSlug);
        WikiPage page = lockedPublishedPage(game, pageSlug);
        page.setLocked(locked);
        log.info("Wiki page {}: pageId={} userId={}", locked ? "locked" : "unlocked", page.getId(), user.id());
        return pageUrl(game.slug(), page.getSlug());
    }

    /** Soft delete: the page and its history are kept but hidden. Returns the URL of the wiki home. */
    @Transactional
    public String delete(String gameSlug, String pageSlug, CurrentUser user) {
        requireModerator(user);
        GameSummary game = access.requireGame(gameSlug);
        WikiPage page = pageRepository.findByGameAndSlugForUpdate(game.id(), pageSlug)
                .filter(p -> p.getStatus() != PageStatus.DELETED)
                .orElseThrow(() -> new NotFoundException("Wiki page not found"));
        long pageId = page.getId();
        publisher.takeDown(page, user.id());
        log.warn("Wiki page deleted: pageId={} userId={}", pageId, user.id());
        return "/games/" + game.slug() + "/wiki";
    }

    // ---- helpers ----

    private WikiPage lockedPublishedPage(GameSummary game, String pageSlug) {
        return pageRepository.findByGameAndSlugForUpdate(game.id(), pageSlug)
                .filter(p -> p.getStatus() == PageStatus.PUBLISHED)
                .orElseThrow(() -> new NotFoundException("Wiki page not found"));
    }

    private static void requireModerator(CurrentUser user) {
        if (!WikiAccess.isModerator(user)) {
            throw new ForbiddenException("Only moderators may do this");
        }
    }

    /** Locked pages are edited by moderators and admins only. */
    private static void requireEditable(WikiPage page, CurrentUser user) {
        if (page.isLocked() && !WikiAccess.isModerator(user)) {
            throw new ForbiddenException("This page is locked");
        }
    }

    private WikiRevision currentRevision(WikiPage page) {
        if (page.getCurrentRevisionId() == null) {
            throw new NotFoundException("Wiki page has no content");
        }
        return revisionRepository.findById(page.getCurrentRevisionId())
                .orElseThrow(() -> new NotFoundException("Wiki page has no content"));
    }

    private Optional<WikiRevision> ownPending(WikiPage page, CurrentUser user) {
        if (user == null) {
            return Optional.empty();
        }
        return revisionRepository.findFirstByPageIdAndAuthorIdAndStatusOrderByIdDesc(page.getId(), user.id(),
                RevisionStatus.PENDING);
    }

    /** A pending edit is replaced; 0 updated rows mean a reviewer decided in the meantime. */
    private void replacePending(WikiRevision pending, String title, String content, String summary) {
        requireBelowReplaceLimit(pending.getAuthorId());
        if (revisionRepository.replacePending(pending.getId(), pending.getAuthorId(), title, content, summary) == 0) {
            throw new WikiValidationException("contentMd", "validation.wiki.pending.reviewed");
        }
                revisionRepository.logReplacement(pending.getAuthorId());
        log.info("Wiki pending revision replaced: revisionId={} pageId={}", pending.getId(), pending.getPageId());
    }

    /** The base revision of a submission: the one the form says when it is an approved revision of this page. */
    private Long baseFor(WikiPage page, Long requested, WikiRevision current) {
        if (requested != null && !requested.equals(current.getId())) {
            Optional<WikiRevision> base = revisionRepository.findByIdAndPageId(requested, page.getId())
                    .filter(revision -> revision.getStatus() == RevisionStatus.APPROVED);
            if (base.isPresent()) {
                return base.get().getId();
            }
        }
        return current.getId();
    }

    /** At most {@value #MAX_PENDING_PER_DAY} pending revisions per user in 24 hours (serialized per user). */
    private void requireBelowPendingLimit(CurrentUser user) {
        revisionRepository.lockUser(user.id());
        long recent = revisionRepository.countByAuthorIdAndStatusAndCreatedAtAfter(user.id(),
                RevisionStatus.PENDING, Instant.now().minus(Duration.ofHours(24)));
        if (recent >= MAX_PENDING_PER_DAY) {
            log.warn("Wiki pending revision limit reached: userId={}", user.id());
            throw new WikiValidationException("contentMd", "validation.wiki.limit");
        }
    }

    /** At most {@value #MAX_REPLACEMENTS_PER_DAY} in-place updates of pending revisions per author in 24 hours. */
    private void requireBelowReplaceLimit(Long authorId) {
        revisionRepository.lockUser(authorId);
        Instant now = Instant.now();
        revisionRepository.purgeReplacements(now.minus(Duration.ofHours(24)));
        if (revisionRepository.countReplacementsSince(authorId, now.minus(Duration.ofHours(24))) >= MAX_REPLACEMENTS_PER_DAY) {
            log.warn("Wiki pending revision update limit reached: userId={}", authorId);
            throw new WikiValidationException("contentMd", "validation.wiki.limit");
        }
    }

    /** Trimmed, inner whitespace collapsed. Never null. */
    static String normalizeTitle(String title) {
        return title == null ? "" : title.strip().replaceAll("\\s+", " ");
    }

    /** Unix line endings and no trailing whitespace at the end; the text is otherwise stored as written. */
    static String normalizeContent(String content) {
        return content == null ? "" : content.replace("\r\n", "\n").replace('\r', '\n').stripTrailing();
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
