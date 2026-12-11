package com.semiheren.lorecaravan.wiki.internal.service;

import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Component;

import com.semiheren.lorecaravan.account.AccountApi;
import com.semiheren.lorecaravan.wiki.internal.entity.WikiPage;
import com.semiheren.lorecaravan.wiki.internal.entity.WikiPageCategory;
import com.semiheren.lorecaravan.wiki.internal.entity.WikiRevision;
import com.semiheren.lorecaravan.wiki.internal.markup.WikiMarkup;
import com.semiheren.lorecaravan.wiki.internal.repository.WikiPageCategoryRepository;
import com.semiheren.lorecaravan.wiki.internal.repository.WikiRevisionRepository;

/**
 * Makes an approved revision the current one: title, status, categories and the author's reputation. The caller holds
 * the page lock and runs inside a transaction.
 */
@Component
public class WikiPublisher {

    /** Reputation for a revision that a reviewer approved (never for direct publishing). */
    public static final int REPUTATION_PER_EDIT = 2;

    static final String PAGE_DELETED_NOTE = "page deleted";

    private static final Logger log = LoggerFactory.getLogger(WikiPublisher.class);

    private final WikiMarkup markup;
    private final WikiPageCategoryRepository categoryRepository;
    private final AccountApi accountApi;
    private final WikiRevisionRepository revisionRepository;

    public WikiPublisher(WikiMarkup markup, WikiPageCategoryRepository categoryRepository, AccountApi accountApi,
            WikiRevisionRepository revisionRepository) {
        this.markup = markup;
        this.categoryRepository = categoryRepository;
        this.accountApi = accountApi;
        this.revisionRepository = revisionRepository;
    }

    public void publish(WikiPage page, WikiRevision revision, boolean grantReputation) {
        page.publish(revision.getTitle(), revision.getId());
        categoryRepository.deleteForPage(page.getId());
        List<WikiPageCategory> categories = markup.categories(revision.getContentMd()).stream()
                .map(category -> new WikiPageCategory(page.getId(), category.slug(), category.name())).toList();
        categoryRepository.saveAll(categories);
        if (grantReputation && revision.getAuthorId() != null) {
            accountApi.adjustReputation(revision.getAuthorId(), REPUTATION_PER_EDIT);
        }
    }

    /**
     * Takes a page down (soft delete) and rejects every revision of it that still waits for review, so nothing of it
     * stays in the queue or can be approved later. The caller holds the page lock. The persistence context is cleared
     * by the bulk update; the page must not be changed afterwards.
     */
    public void takeDown(WikiPage page, Long actorId) {
        page.markDeleted();
        int rejected = revisionRepository.rejectAllPending(page.getId(), actorId, PAGE_DELETED_NOTE, Instant.now());
        log.info("Wiki page taken down: pageId={} pendingRevisionsRejected={}", page.getId(), rejected);
    }
}
