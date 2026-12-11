package com.semiheren.lorecaravan.build.internal.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.semiheren.lorecaravan.build.internal.dto.BuildRow;
import com.semiheren.lorecaravan.build.internal.entity.Build;

/**
 * Lists are fetched in two steps: a query for the ordered ids of one page, then one query for the light rows of
 * those ids (no N+1, no JSON/description columns in lists).
 */
public interface BuildRepository extends JpaRepository<Build, Long> {

    String PUBLISHED = "com.semiheren.lorecaravan.build.internal.entity.ContentStatus.PUBLISHED";

    String FILTER = " from Build b where b.gameId = :gameId and b.status = " + PUBLISHED
            + " and (:anyClass = true or b.classId = :classId)"
            + " and (:anyPlaystyle = true or b.playstyle = :playstyle)"
            + " and (:anyPatch = true or b.patchId = :patchId)";

    @Query("select count(b)" + FILTER)
    long countFiltered(@Param("gameId") Long gameId, @Param("anyClass") boolean anyClass,
            @Param("classId") Long classId, @Param("anyPlaystyle") boolean anyPlaystyle,
            @Param("playstyle") com.semiheren.lorecaravan.build.internal.entity.Playstyle playstyle,
            @Param("anyPatch") boolean anyPatch, @Param("patchId") Long patchId);

    @Query("select b.id" + FILTER + " order by b.score desc, b.id desc")
    List<Long> idsTop(@Param("gameId") Long gameId, @Param("anyClass") boolean anyClass,
            @Param("classId") Long classId, @Param("anyPlaystyle") boolean anyPlaystyle,
            @Param("playstyle") com.semiheren.lorecaravan.build.internal.entity.Playstyle playstyle,
            @Param("anyPatch") boolean anyPatch, @Param("patchId") Long patchId, Pageable pageable);

    @Query("select b.id" + FILTER + " order by b.createdAt desc, b.id desc")
    List<Long> idsNewest(@Param("gameId") Long gameId, @Param("anyClass") boolean anyClass,
            @Param("classId") Long classId, @Param("anyPlaystyle") boolean anyPlaystyle,
            @Param("playstyle") com.semiheren.lorecaravan.build.internal.entity.Playstyle playstyle,
            @Param("anyPatch") boolean anyPatch, @Param("patchId") Long patchId, Pageable pageable);

    /**
     * Trending: score decays with age, {@code score / (age_hours + 2) ^ 1.5}. The playstyle is passed as text
     * (empty when unused).
     */
    @Query(value = "select b.id from builds b where b.game_id = :gameId and b.status = 'PUBLISHED' "
            + "and (:anyClass = true or b.class_id = :classId) "
            + "and (:anyPlaystyle = true or b.playstyle = :playstyle) "
            + "and (:anyPatch = true or b.patch_id = :patchId) "
            + "order by b.score / power(extract(epoch from now() - b.created_at) / 3600 + 2, 1.5) desc, b.id desc "
            + "limit :limit offset :offset", nativeQuery = true)
    List<Long> idsTrending(@Param("gameId") Long gameId, @Param("anyClass") boolean anyClass,
            @Param("classId") Long classId, @Param("anyPlaystyle") boolean anyPlaystyle,
            @Param("playstyle") String playstyle, @Param("anyPatch") boolean anyPatch,
            @Param("patchId") Long patchId, @Param("limit") int limit, @Param("offset") long offset);

    /** Trending ids across several games (home page, ARA-02). */
    @Query(value = "select b.id from builds b where b.game_id in (:gameIds) and b.status = 'PUBLISHED' "
            + "order by b.score / power(extract(epoch from now() - b.created_at) / 3600 + 2, 1.5) desc, b.id desc "
            + "limit :limit", nativeQuery = true)
    List<Long> idsTrendingOfGames(@Param("gameIds") Collection<Long> gameIds, @Param("limit") int limit);

    @Query("select new com.semiheren.lorecaravan.build.internal.dto.BuildRow(b.id, b.gameId, b.title, b.slug, "
            + "b.classId, b.patchId, b.playstyle, b.score, b.authorId, b.createdAt, b.markedOutdated) "
            + "from Build b where b.id in :ids")
    List<BuildRow> findRows(@Param("ids") Collection<Long> ids);

    @Query("select new com.semiheren.lorecaravan.build.internal.dto.BuildRow(b.id, b.gameId, b.title, b.slug, "
            + "b.classId, b.patchId, b.playstyle, b.score, b.authorId, b.createdAt, b.markedOutdated) "
            + "from Build b where b.authorId = :authorId and b.gameId in :gameIds and b.status = " + PUBLISHED
            + " order by b.createdAt desc, b.id desc")
    List<BuildRow> findRecentByAuthor(@Param("authorId") Long authorId, @Param("gameIds") Collection<Long> gameIds,
            Pageable pageable);

    @Query("select new com.semiheren.lorecaravan.build.internal.dto.ContentLink(b.id, b.gameId, b.title, b.slug, "
            + "b.authorId, b.status) from Build b where b.id in :ids")
    List<com.semiheren.lorecaravan.build.internal.dto.ContentLink> findLinks(@Param("ids") Collection<Long> ids);

    /** Published builds of the author in the given games (the caller passes only published MMORPG games). */
    @Query("select count(b) from Build b where b.authorId = :authorId and b.gameId in :gameIds and b.status = "
            + PUBLISHED)
    long countByAuthor(@Param("authorId") Long authorId, @Param("gameIds") Collection<Long> gameIds);

    /** Games in which the author has published builds (candidates for the visibility check). */
    @Query("select distinct b.gameId from Build b where b.authorId = :authorId and b.status = " + PUBLISHED)
    List<Long> findPublishedGameIdsByAuthor(@Param("authorId") Long authorId);

    @Query("select b from Build b where b.id = :id and b.gameId = :gameId and b.status = " + PUBLISHED)
    Optional<Build> findPublished(@Param("id") Long id, @Param("gameId") Long gameId);

    /** Atomic score change (concurrent votes never lose updates). */
    @Modifying
    @Query(value = "update builds set score = score + :delta where id = :id", nativeQuery = true)
    int addScore(@Param("id") Long id, @Param("delta") int delta);
}
