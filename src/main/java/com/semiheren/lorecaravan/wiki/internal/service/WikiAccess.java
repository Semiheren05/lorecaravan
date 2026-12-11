package com.semiheren.lorecaravan.wiki.internal.service;

import java.util.Optional;

import org.springframework.stereotype.Component;

import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.catalog.CatalogApi;
import com.semiheren.lorecaravan.catalog.GameSummary;
import com.semiheren.lorecaravan.shared.error.NotFoundException;
import com.semiheren.lorecaravan.wiki.internal.dto.WikiGameHeader;
import com.semiheren.lorecaravan.wiki.internal.entity.PageStatus;
import com.semiheren.lorecaravan.wiki.internal.entity.RevisionStatus;
import com.semiheren.lorecaravan.wiki.internal.entity.WikiPage;
import com.semiheren.lorecaravan.wiki.internal.entity.WikiRevision;
import com.semiheren.lorecaravan.wiki.internal.repository.WikiPageRepository;
import com.semiheren.lorecaravan.wiki.internal.repository.WikiRevisionRepository;

/** Game lookup, roles and visibility rules of the wiki. Every published game has a wiki. */
@Component
public class WikiAccess {

    private final CatalogApi catalogApi;
    private final WikiPageRepository pageRepository;
    private final WikiRevisionRepository revisionRepository;

    public WikiAccess(CatalogApi catalogApi, WikiPageRepository pageRepository,
            WikiRevisionRepository revisionRepository) {
        this.catalogApi = catalogApi;
        this.pageRepository = pageRepository;
        this.revisionRepository = revisionRepository;
    }

    /** Editors, moderators and admins review edits and publish without approval. */
    public static boolean isReviewer(CurrentUser user) {
        return user != null && (user.hasRole("EDITOR") || user.hasRole("MODERATOR") || user.hasRole("ADMIN"));
    }

    /** Moderators and admins lock, unlock and delete pages and edit locked pages. */
    public static boolean isModerator(CurrentUser user) {
        return user != null && (user.hasRole("MODERATOR") || user.hasRole("ADMIN"));
    }

    /** User id for queries; -1 matches no author. */
    public static long viewerId(CurrentUser user) {
        return user == null ? -1L : user.id();
    }

    public GameSummary requireGame(String slug) {
        return catalogApi.findPublishedGame(slug).orElseThrow(() -> new NotFoundException("Game not found"));
    }

    public static WikiGameHeader header(GameSummary game) {
        return new WikiGameHeader(game.id(), game.slug(), game.name(), game.isMmorpg());
    }

    /**
     * The page as far as the viewer may see it: deleted pages are gone; a page whose first revision is not approved
     * is visible to reviewers and to the people who wrote a revision of it only.
     */
    public WikiPage requireVisiblePage(GameSummary game, String pageSlug, CurrentUser viewer) {
        return findVisiblePage(game, pageSlug, viewer)
                .orElseThrow(() -> new NotFoundException("Wiki page not found"));
    }

    /** Same rule as {@link #requireVisiblePage}, empty instead of a 404. */
    public Optional<WikiPage> findVisiblePage(GameSummary game, String pageSlug, CurrentUser viewer) {
        return pageRepository.findByGameIdAndSlug(game.id(), pageSlug)
                .filter(p -> p.getStatus() != PageStatus.DELETED).filter(p -> isVisible(p, viewer));
    }

    /** Whether the viewer may know the (not deleted) page exists: pending pages only for reviewers and their authors. */
    public boolean isVisible(WikiPage page, CurrentUser viewer) {
        if (page.getStatus() == PageStatus.DELETED) {
            return false;
        }
        return page.getStatus() != PageStatus.PENDING || isReviewer(viewer)
                || (viewer != null && revisionRepository.existsByPageIdAndAuthorId(page.getId(), viewer.id()));
    }

    /** Approved revisions are public; pending and rejected ones only for their author and reviewers. */
    public boolean canSee(WikiRevision revision, CurrentUser viewer) {
        if (revision.getStatus() == RevisionStatus.APPROVED || isReviewer(viewer)) {
            return true;
        }
        return viewer != null && revision.getAuthorId() != null && revision.getAuthorId() == viewer.id();
    }

    /** The revision of the page, or a 404 when it belongs to another page or the viewer may not see it. */
    public WikiRevision requireVisibleRevision(WikiPage page, long revisionId, CurrentUser viewer) {
        return revisionRepository.findByIdAndPageId(revisionId, page.getId())
                .filter(revision -> canSee(revision, viewer))
                .orElseThrow(() -> new NotFoundException("Revision not found"));
    }
}
