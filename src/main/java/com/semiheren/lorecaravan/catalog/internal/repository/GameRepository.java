package com.semiheren.lorecaravan.catalog.internal.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.semiheren.lorecaravan.catalog.GameSummary;
import com.semiheren.lorecaravan.catalog.internal.dto.AdminGameRow;
import com.semiheren.lorecaravan.catalog.internal.dto.GameCardRow;
import com.semiheren.lorecaravan.catalog.internal.dto.GenreOfGameRow;
import com.semiheren.lorecaravan.catalog.internal.entity.Game;
import com.semiheren.lorecaravan.catalog.internal.entity.GameStatus;

// Only one collection is join-fetched (genres); platforms and tags are loaded by @BatchSize selects, which avoids a cartesian product.
public interface GameRepository extends JpaRepository<Game, Long> {

    String PUBLISHED_FILTER = " from Game g where g.status = com.semiheren.lorecaravan.catalog.internal.entity.GameStatus.PUBLISHED"
            + " and (:allGenres = true or exists (select 1 from g.genres ge where ge.slug = :genre))"
            + " and (:allPlatforms = true or exists (select 1 from g.platforms p where p.slug = :platform))"
            + " and (:anyType = true or g.mmorpg = true)";

    /** One page of published games; genres are loaded for the whole page by {@link #findGenresOf}. */
    @Query(value = "select new com.semiheren.lorecaravan.catalog.internal.dto.GameCardRow(g.id, g.slug, g.name, g.coverMediaId)" + PUBLISHED_FILTER,
            countQuery = "select count(g)" + PUBLISHED_FILTER)
    Page<GameCardRow> findPublishedCards(@Param("allGenres") boolean allGenres, @Param("genre") String genre,
            @Param("allPlatforms") boolean allPlatforms, @Param("platform") String platform,
            @Param("anyType") boolean anyType, Pageable pageable);

    @Query("select new com.semiheren.lorecaravan.catalog.internal.dto.GenreOfGameRow(g.id, ge.name) from Game g join g.genres ge "
            + "where g.id in :ids order by ge.name")
    List<GenreOfGameRow> findGenresOf(@Param("ids") Collection<Long> ids);

    @EntityGraph(attributePaths = {"genres"})
    @Query("select g from Game g where g.slug = :slug")
    Optional<Game> findWithRelationsBySlug(@Param("slug") String slug);

    @EntityGraph(attributePaths = {"genres"})
    @Query("select g from Game g where g.id = :id")
    Optional<Game> findWithRelationsById(@Param("id") Long id);

    Optional<Game> findBySlug(String slug);

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, Long id);

    long countByStatus(GameStatus status);

    @Query("select g.slug as slug, g.name as name from Game g where lower(g.name) = lower(:name) "
            + "and g.status = com.semiheren.lorecaravan.catalog.internal.entity.GameStatus.PUBLISHED order by g.id")
    List<GameLink> findPublishedLinksByName(@Param("name") String name);

    @Query("select new com.semiheren.lorecaravan.catalog.internal.dto.AdminGameRow(g.id, g.slug, g.name, g.status, g.releaseDate) from Game g "
            + "where lower(g.name) like :pattern escape '!'")
    Page<AdminGameRow> searchForAdmin(@Param("pattern") String pattern, Pageable pageable);

    @Query("select new com.semiheren.lorecaravan.catalog.GameSummary(g.id, g.slug, g.name, g.mmorpg) from Game g "
            + "where g.slug = :slug and g.status = com.semiheren.lorecaravan.catalog.internal.entity.GameStatus.PUBLISHED")
    Optional<GameSummary> findPublishedSummaryBySlug(@Param("slug") String slug);

    @Query("select new com.semiheren.lorecaravan.catalog.GameSummary(g.id, g.slug, g.name, g.mmorpg) from Game g "
            + "where g.id = :id and g.status = com.semiheren.lorecaravan.catalog.internal.entity.GameStatus.PUBLISHED")
    Optional<GameSummary> findPublishedSummaryById(@Param("id") Long id);

    @Query("select new com.semiheren.lorecaravan.catalog.GameSummary(g.id, g.slug, g.name, g.mmorpg) from Game g "
            + "where g.id in :ids and g.status = com.semiheren.lorecaravan.catalog.internal.entity.GameStatus.PUBLISHED")
    List<GameSummary> findPublishedSummariesByIds(@Param("ids") Collection<Long> ids);

    /** Slug and name of a game (interface projection). */
    interface GameLink {
        String getSlug();

        String getName();
    }
}
