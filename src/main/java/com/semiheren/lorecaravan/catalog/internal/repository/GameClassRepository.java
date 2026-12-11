package com.semiheren.lorecaravan.catalog.internal.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.semiheren.lorecaravan.catalog.internal.entity.GameClass;

public interface GameClassRepository extends JpaRepository<GameClass, Long> {

    @Query("select c from GameClass c where c.gameId = :gameId order by c.sortOrder asc, c.name asc, c.id asc")
    List<GameClass> findByGameIdOrdered(@Param("gameId") Long gameId);

    boolean existsByGameIdAndSlug(Long gameId, String slug);

    @Modifying
    @Query("delete from GameClass c where c.id = :id and c.gameId = :gameId")
    int deleteByIdAndGameId(@Param("id") Long id, @Param("gameId") Long gameId);
}
