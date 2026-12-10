package com.semiheren.lorecaravan.catalog.internal.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.semiheren.lorecaravan.catalog.internal.entity.GamePatch;

public interface GamePatchRepository extends JpaRepository<GamePatch, Long> {

    Optional<GamePatch> findFirstByGameIdOrderByReleasedAtDescIdDesc(Long gameId);

    List<GamePatch> findByGameIdOrderByReleasedAtDescIdDesc(Long gameId);

    /** Patches of a published game, newest first (empty for drafts and unknown games). */
    @Query("select p from GamePatch p join Game g on g.id = p.gameId where p.gameId = :gameId "
            + "and g.status = com.semiheren.lorecaravan.catalog.internal.entity.GameStatus.PUBLISHED "
            + "order by p.releasedAt desc, p.id desc")
    List<GamePatch> findPublishedByGameId(@Param("gameId") Long gameId, Pageable pageable);

    boolean existsByGameIdAndVersion(Long gameId, String version);

    @Modifying
    @Query("delete from GamePatch p where p.id = :id and p.gameId = :gameId")
    int deleteByIdAndGameId(@Param("id") Long id, @Param("gameId") Long gameId);
}
