package com.semiheren.lorecaravan.wiki.internal.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.semiheren.lorecaravan.wiki.internal.dto.AuthoredPageRow;
import com.semiheren.lorecaravan.wiki.internal.dto.HistoryRow;
import com.semiheren.lorecaravan.wiki.internal.dto.QueueRow;
import com.semiheren.lorecaravan.wiki.internal.entity.RejectReason;
import com.semiheren.lorecaravan.wiki.internal.entity.RevisionStatus;
import com.semiheren.lorecaravan.wiki.internal.entity.WikiRevision;

public interface WikiRevisionRepository extends JpaRepository<WikiRevision, Long> {

    String PENDING = "com.semiheren.lorecaravan.wiki.internal.entity.RevisionStatus.PENDING";
    String APPROVED = "com.semiheren.lorecaravan.wiki.internal.entity.RevisionStatus.APPROVED";
    String PAGE_DELETED = "com.semiheren.lorecaravan.wiki.internal.entity.PageStatus.DELETED";
    String PAGE_PUBLISHED = "com.semiheren.lorecaravan.wiki.internal.entity.PageStatus.PUBLISHED";
    String PAGE_PENDING = "com.semiheren.lorecaravan.wiki.internal.entity.PageStatus.PENDING";

    Optional<WikiRevision> findByIdAndPageId(Long id, Long pageId);

    long countByAuthorIdAndStatusAndCreatedAtAfter(Long authorId, RevisionStatus status, Instant after);

    Optional<WikiRevision> findFirstByPageIdAndAuthorIdAndStatusOrderByIdDesc(Long pageId, Long authorId,
            RevisionStatus status);

    Optional<WikiRevision> findFirstByPageIdAndStatusOrderByIdAsc(Long pageId, RevisionStatus status);

    boolean existsByPageIdAndAuthorId(Long pageId, Long authorId);

    /** Per-user advisory lock held until the end of the transaction (serializes the pending revision limit). */
    @Query(value = "select 1 from (select pg_advisory_xact_lock(hashtextextended('wiki-revision:' || :userId, 0))) l",
            nativeQuery = true)
    int lockUser(@Param("userId") long userId);

    @Query("select r.pageId from WikiRevision r where r.id = :id")
    Optional<Long> findPageId(@Param("id") Long id);

    /** Conditional approval: affects 0 rows when the revision is no longer PENDING (lost race). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update WikiRevision r set r.status = com.semiheren.lorecaravan.wiki.internal.entity.RevisionStatus.APPROVED, r.reviewerId = :reviewerId, "
            + "r.reviewedAt = :now where r.id = :id and r.version = :version "
            + "and r.status = com.semiheren.lorecaravan.wiki.internal.entity.RevisionStatus.PENDING")
    int approveIfPending(@Param("id") Long id, @Param("version") int version, @Param("reviewerId") Long reviewerId,
            @Param("now") Instant now);

    /** Conditional rejection: affects 0 rows when the revision is no longer PENDING. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update WikiRevision r set r.status = com.semiheren.lorecaravan.wiki.internal.entity.RevisionStatus.REJECTED, r.reviewerId = :reviewerId, "
            + "r.rejectReason = :reason, r.reviewNote = :note, r.reviewedAt = :now "
            + "where r.id = :id and r.version = :version "
            + "and r.status = com.semiheren.lorecaravan.wiki.internal.entity.RevisionStatus.PENDING")
    int rejectIfPending(@Param("id") Long id, @Param("version") int version, @Param("reviewerId") Long reviewerId,
            @Param("reason") RejectReason reason, @Param("note") String note, @Param("now") Instant now);

    /** The author replaces a pending revision of theirs; affects 0 rows when it was reviewed in the meantime. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update WikiRevision r set r.title = :title, r.contentMd = :content, r.summary = :summary, "
            + "r.version = r.version + 1 "
            + "where r.id = :id and r.authorId = :authorId and r.status = com.semiheren.lorecaravan.wiki.internal.entity.RevisionStatus.PENDING")
    int replacePending(@Param("id") Long id, @Param("authorId") Long authorId, @Param("title") String title,
            @Param("content") String content, @Param("summary") String summary);

    /** The pending revisions of a page are rejected together when the page goes away. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update WikiRevision r set r.status = com.semiheren.lorecaravan.wiki.internal.entity.RevisionStatus.REJECTED, "
            + "r.reviewerId = :reviewerId, r.rejectReason = com.semiheren.lorecaravan.wiki.internal.entity.RejectReason.OTHER, "
            + "r.reviewNote = :note, r.reviewedAt = :now where r.pageId = :pageId "
            + "and r.status = com.semiheren.lorecaravan.wiki.internal.entity.RevisionStatus.PENDING")
    int rejectAllPending(@Param("pageId") Long pageId, @Param("reviewerId") Long reviewerId, @Param("note") String note,
            @Param("now") Instant now);

    /** Records an in-place replacement of a pending revision (rate limit of the author). */
    @Modifying
    @Query(value = "insert into wiki_revision_replacements (author_id) values (:authorId)", nativeQuery = true)
    int logReplacement(@Param("authorId") long authorId);

    @Query(value = "select count(*) from wiki_revision_replacements where author_id = :authorId and created_at > :since",
            nativeQuery = true)
    long countReplacementsSince(@Param("authorId") long authorId, @Param("since") Instant since);

    @Modifying
    @Query(value = "delete from wiki_revision_replacements where created_at <= :before", nativeQuery = true)
    int purgeReplacements(@Param("before") Instant before);

    @Query("select new com.semiheren.lorecaravan.wiki.internal.dto.HistoryRow(r.id, r.status, r.authorId, "
            + "r.summary, r.createdAt) from WikiRevision r where r.pageId = :pageId "
            + "and (r.status = com.semiheren.lorecaravan.wiki.internal.entity.RevisionStatus.APPROVED or :reviewer = true or r.authorId = :viewerId) "
            + "order by r.id desc")
    List<HistoryRow> history(@Param("pageId") Long pageId, @Param("reviewer") boolean reviewer,
            @Param("viewerId") Long viewerId, Pageable pageable);

    @Query("select count(r) from WikiRevision r where r.pageId = :pageId "
            + "and (r.status = com.semiheren.lorecaravan.wiki.internal.entity.RevisionStatus.APPROVED or :reviewer = true or r.authorId = :viewerId)")
    long countHistory(@Param("pageId") Long pageId, @Param("reviewer") boolean reviewer,
            @Param("viewerId") Long viewerId);

    /** The newest visible revision older than {@code beforeId} (the "previous" one of the last row of a page). */
    @Query("select max(r.id) from WikiRevision r where r.pageId = :pageId and r.id < :beforeId "
            + "and (r.status = com.semiheren.lorecaravan.wiki.internal.entity.RevisionStatus.APPROVED or :reviewer = true or r.authorId = :viewerId)")
    Long previousVisibleId(@Param("pageId") Long pageId, @Param("beforeId") Long beforeId,
            @Param("reviewer") boolean reviewer, @Param("viewerId") Long viewerId);

    String QUEUE_FROM = " from WikiRevision r join WikiPage p on p.id = r.pageId where r.status = com.semiheren.lorecaravan.wiki.internal.entity.RevisionStatus.PENDING "
            + "and p.status <> com.semiheren.lorecaravan.wiki.internal.entity.PageStatus.DELETED and (:anyGame = true or p.gameId = :gameId)";

    @Query("select new com.semiheren.lorecaravan.wiki.internal.dto.QueueRow(r.id, p.gameId, p.slug, r.title, "
            + "r.authorId, r.summary, r.createdAt, case when p.status = com.semiheren.lorecaravan.wiki.internal.entity.PageStatus.PENDING then true else false end)"
            + QUEUE_FROM + " order by r.createdAt asc, r.id asc")
    List<QueueRow> queue(@Param("anyGame") boolean anyGame, @Param("gameId") Long gameId, Pageable pageable);

    @Query("select count(r)" + QUEUE_FROM)
    long countQueue(@Param("anyGame") boolean anyGame, @Param("gameId") Long gameId);

    @Query("select distinct p.gameId from WikiRevision r join WikiPage p on p.id = r.pageId "
            + "where r.status = com.semiheren.lorecaravan.wiki.internal.entity.RevisionStatus.PENDING and p.status <> com.semiheren.lorecaravan.wiki.internal.entity.PageStatus.DELETED")
    List<Long> gameIdsWithPending();

    /** Games in which the author has approved revisions of published pages. */
    @Query("select distinct p.gameId from WikiRevision r join WikiPage p on p.id = r.pageId "
            + "where r.authorId = :authorId and r.status = com.semiheren.lorecaravan.wiki.internal.entity.RevisionStatus.APPROVED "
            + "and p.status = com.semiheren.lorecaravan.wiki.internal.entity.PageStatus.PUBLISHED")
    List<Long> findPublishedGameIdsByAuthor(@Param("authorId") Long authorId);

    @Query("select count(r) from WikiRevision r join WikiPage p on p.id = r.pageId "
            + "where r.authorId = :authorId and r.status = com.semiheren.lorecaravan.wiki.internal.entity.RevisionStatus.APPROVED "
            + "and p.status = com.semiheren.lorecaravan.wiki.internal.entity.PageStatus.PUBLISHED and p.gameId in :gameIds")
    long countApprovedByAuthor(@Param("authorId") Long authorId, @Param("gameIds") Collection<Long> gameIds);

    @Query("select new com.semiheren.lorecaravan.wiki.internal.dto.AuthoredPageRow(p.id, p.gameId, p.slug, p.title, "
            + "max(r.createdAt)) from WikiRevision r join WikiPage p on p.id = r.pageId "
            + "where r.authorId = :authorId and r.status = com.semiheren.lorecaravan.wiki.internal.entity.RevisionStatus.APPROVED "
            + "and p.status = com.semiheren.lorecaravan.wiki.internal.entity.PageStatus.PUBLISHED and p.gameId in :gameIds "
            + "group by p.id, p.gameId, p.slug, p.title order by max(r.createdAt) desc, p.id desc")
    List<AuthoredPageRow> recentPagesByAuthor(@Param("authorId") Long authorId,
            @Param("gameIds") Collection<Long> gameIds, Pageable pageable);
}
