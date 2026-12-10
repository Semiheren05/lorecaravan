package com.semiheren.lorecaravan.catalog.internal.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.semiheren.lorecaravan.catalog.internal.dto.GameCardRow;
import com.semiheren.lorecaravan.catalog.internal.entity.GameFollow;
import com.semiheren.lorecaravan.catalog.internal.entity.GameFollowId;

public interface GameFollowRepository extends JpaRepository<GameFollow, GameFollowId> {

    /** Idempotent: a second insert for the same pair is ignored (also race-safe). */
    @Modifying
    @Query(value = "insert into game_follows (user_id, game_id) values (:userId, :gameId) on conflict do nothing",
            nativeQuery = true)
    int insertIgnore(@Param("userId") Long userId, @Param("gameId") Long gameId);

    @Modifying
    @Query("delete from GameFollow f where f.id.userId = :userId and f.id.gameId = :gameId")
    int deleteFollow(@Param("userId") Long userId, @Param("gameId") Long gameId);

    @Query("select count(f) from GameFollow f where f.id.gameId = :gameId")
    long countFollowers(@Param("gameId") Long gameId);

    @Query("select f.id.gameId from GameFollow f join Game g on g.id = f.id.gameId "
            + "where f.id.userId = :userId and g.status = com.semiheren.lorecaravan.catalog.internal.entity.GameStatus.PUBLISHED")
    List<Long> findFollowedPublishedGameIds(@Param("userId") Long userId);

    @Query("select new com.semiheren.lorecaravan.catalog.internal.dto.GameCardRow(g.id, g.slug, g.name, g.coverMediaId) "
            + "from GameFollow f join Game g on g.id = f.id.gameId "
            + "where f.id.userId = :userId and g.status = com.semiheren.lorecaravan.catalog.internal.entity.GameStatus.PUBLISHED "
            + "order by f.createdAt desc")
    List<GameCardRow> findFollowedCards(@Param("userId") Long userId);
}
