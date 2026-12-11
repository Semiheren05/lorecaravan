package com.semiheren.lorecaravan.build.internal.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.semiheren.lorecaravan.build.internal.dto.RecipeRow;
import com.semiheren.lorecaravan.build.internal.entity.Recipe;

/** Same two-step list fetching as {@link BuildRepository}. */
public interface RecipeRepository extends JpaRepository<Recipe, Long> {

    String PUBLISHED = "com.semiheren.lorecaravan.build.internal.entity.ContentStatus.PUBLISHED";

    String FILTER = " from Recipe r where r.gameId = :gameId and r.status = " + PUBLISHED
            + " and (:anyProfession = true or r.profession = :profession)"
            + " and (:anyPatch = true or r.patchId = :patchId)";

    @Query("select count(r)" + FILTER)
    long countFiltered(@Param("gameId") Long gameId, @Param("anyProfession") boolean anyProfession,
            @Param("profession") String profession, @Param("anyPatch") boolean anyPatch,
            @Param("patchId") Long patchId);

    @Query("select r.id" + FILTER + " order by r.score desc, r.id desc")
    List<Long> idsTop(@Param("gameId") Long gameId, @Param("anyProfession") boolean anyProfession,
            @Param("profession") String profession, @Param("anyPatch") boolean anyPatch,
            @Param("patchId") Long patchId, Pageable pageable);

    @Query("select r.id" + FILTER + " order by r.createdAt desc, r.id desc")
    List<Long> idsNewest(@Param("gameId") Long gameId, @Param("anyProfession") boolean anyProfession,
            @Param("profession") String profession, @Param("anyPatch") boolean anyPatch,
            @Param("patchId") Long patchId, Pageable pageable);

    @Query(value = "select r.id from recipes r where r.game_id = :gameId and r.status = 'PUBLISHED' "
            + "and (:anyProfession = true or r.profession = :profession) "
            + "and (:anyPatch = true or r.patch_id = :patchId) "
            + "order by r.score / power(extract(epoch from now() - r.created_at) / 3600 + 2, 1.5) desc, r.id desc "
            + "limit :limit offset :offset", nativeQuery = true)
    List<Long> idsTrending(@Param("gameId") Long gameId, @Param("anyProfession") boolean anyProfession,
            @Param("profession") String profession, @Param("anyPatch") boolean anyPatch,
            @Param("patchId") Long patchId, @Param("limit") int limit, @Param("offset") long offset);

    @Query("select new com.semiheren.lorecaravan.build.internal.dto.RecipeRow(r.id, r.gameId, r.itemName, r.slug, "
            + "r.profession, r.requiredLevel, r.patchId, r.score, r.authorId, r.createdAt) "
            + "from Recipe r where r.id in :ids")
    List<RecipeRow> findRows(@Param("ids") Collection<Long> ids);

    @Query("select new com.semiheren.lorecaravan.build.internal.dto.ContentLink(r.id, r.gameId, r.itemName, r.slug, "
            + "r.authorId, r.status) from Recipe r where r.id in :ids")
    List<com.semiheren.lorecaravan.build.internal.dto.ContentLink> findLinks(@Param("ids") Collection<Long> ids);

    @Query("select distinct r.profession from Recipe r where r.gameId = :gameId and r.status = " + PUBLISHED
            + " order by r.profession")
    List<String> findProfessions(@Param("gameId") Long gameId);

    @Query("select r from Recipe r where r.id = :id and r.gameId = :gameId and r.status = " + PUBLISHED)
    Optional<Recipe> findPublished(@Param("id") Long id, @Param("gameId") Long gameId);

    @Modifying
    @Query(value = "update recipes set score = score + :delta where id = :id", nativeQuery = true)
    int addScore(@Param("id") Long id, @Param("delta") int delta);
}
