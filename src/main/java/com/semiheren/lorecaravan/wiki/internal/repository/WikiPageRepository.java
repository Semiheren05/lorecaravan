package com.semiheren.lorecaravan.wiki.internal.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.semiheren.lorecaravan.wiki.internal.dto.CategoryRow;
import com.semiheren.lorecaravan.wiki.internal.dto.PageRow;
import com.semiheren.lorecaravan.wiki.internal.entity.WikiPage;

public interface WikiPageRepository extends JpaRepository<WikiPage, Long> {

    String PUBLISHED = "com.semiheren.lorecaravan.wiki.internal.entity.PageStatus.PUBLISHED";
    String DELETED = "com.semiheren.lorecaravan.wiki.internal.entity.PageStatus.DELETED";

    /** The live (not deleted) page of the slug; a deleted page keeps its row but its slug is free again. */
    @Query("select p from WikiPage p where p.gameId = :gameId and p.slug = :slug and p.status <> "
            + DELETED)
    Optional<WikiPage> findByGameIdAndSlug(@Param("gameId") Long gameId, @Param("slug") String slug);

    /** Loads the page with a row lock: edits, approvals and moderation of one page run one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from WikiPage p where p.gameId = :gameId and p.slug = :slug and p.status <> " + DELETED)
    Optional<WikiPage> findByGameAndSlugForUpdate(@Param("gameId") Long gameId, @Param("slug") String slug);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from WikiPage p where p.id = :id")
    Optional<WikiPage> findByIdForUpdate(@Param("id") Long id);

    /** The slugs among {@code slugs} that are published pages of the game (one query for all links of a page). */
    @Query("select p.slug from WikiPage p where p.gameId = :gameId and p.status = " + PUBLISHED
            + " and p.slug in :slugs")
    List<String> findPublishedSlugs(@Param("gameId") Long gameId, @Param("slugs") Collection<String> slugs);

    @Query("select new com.semiheren.lorecaravan.wiki.internal.dto.PageRow(p.slug, p.title, p.updatedAt) "
            + "from WikiPage p where p.gameId = :gameId and p.status = " + PUBLISHED
            + " and lower(p.title) like :pattern escape '!' order by lower(p.title), p.id")
    List<PageRow> listPublished(@Param("gameId") Long gameId, @Param("pattern") String pattern, Pageable pageable);

    @Query("select count(p) from WikiPage p where p.gameId = :gameId and p.status = " + PUBLISHED
            + " and lower(p.title) like :pattern escape '!'")
    long countPublished(@Param("gameId") Long gameId, @Param("pattern") String pattern);

    @Query("select count(p) from WikiPage p where p.gameId = :gameId and p.status = " + PUBLISHED)
    long countPublishedOfGame(@Param("gameId") Long gameId);

    @Query("select new com.semiheren.lorecaravan.wiki.internal.dto.CategoryRow(c.id.categorySlug, "
            + "max(c.categoryName), count(c)) from WikiPageCategory c join WikiPage p on p.id = c.id.pageId "
            + "where p.gameId = :gameId and p.status = " + PUBLISHED
            + " group by c.id.categorySlug order by lower(max(c.categoryName)), c.id.categorySlug")
    List<CategoryRow> categories(@Param("gameId") Long gameId, Pageable pageable);

    @Query("select new com.semiheren.lorecaravan.wiki.internal.dto.PageRow(p.slug, p.title, p.updatedAt) "
            + "from WikiPageCategory c join WikiPage p on p.id = c.id.pageId "
            + "where p.gameId = :gameId and p.status = " + PUBLISHED + " and c.id.categorySlug = :categorySlug "
            + "order by lower(p.title), p.id")
    List<PageRow> listInCategory(@Param("gameId") Long gameId, @Param("categorySlug") String categorySlug,
            Pageable pageable);

    @Query("select count(c) from WikiPageCategory c join WikiPage p on p.id = c.id.pageId "
            + "where p.gameId = :gameId and p.status = " + PUBLISHED + " and c.id.categorySlug = :categorySlug")
    long countInCategory(@Param("gameId") Long gameId, @Param("categorySlug") String categorySlug);

    @Query("select c.categoryName from WikiPageCategory c join WikiPage p on p.id = c.id.pageId "
            + "where p.gameId = :gameId and p.status = " + PUBLISHED + " and c.id.categorySlug = :categorySlug")
    List<String> categoryNames(@Param("gameId") Long gameId, @Param("categorySlug") String categorySlug,
            Pageable pageable);
}
