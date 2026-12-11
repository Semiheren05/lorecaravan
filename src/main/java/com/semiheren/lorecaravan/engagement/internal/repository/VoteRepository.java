package com.semiheren.lorecaravan.engagement.internal.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.semiheren.lorecaravan.engagement.TargetType;
import com.semiheren.lorecaravan.engagement.internal.entity.Vote;
import com.semiheren.lorecaravan.engagement.internal.entity.VoteId;

public interface VoteRepository extends JpaRepository<Vote, VoteId> {

    /** Row lock: concurrent votes of the same user on the same target are serialized. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Vote v where v.id.userId = :userId and v.id.targetType = :type and v.id.targetId = :targetId")
    Optional<Vote> findForUpdate(@Param("userId") Long userId, @Param("type") TargetType type,
            @Param("targetId") Long targetId);

    /** Idempotent insert; returns 0 when the user already has a vote on the target. */
    @Modifying
    @Query(value = "insert into votes (user_id, target_type, target_id, value) "
            + "values (:userId, :type, :targetId, :value) on conflict do nothing", nativeQuery = true)
    int insertIgnore(@Param("userId") Long userId, @Param("type") String type, @Param("targetId") Long targetId,
            @Param("value") int value);

    @Query("select new com.semiheren.lorecaravan.engagement.internal.repository.VoteCountRow("
            + "v.id.targetId, count(case when v.value = 1 then 1 end), count(case when v.value = -1 then 1 end)) "
            + "from Vote v where v.id.targetType = :type and v.id.targetId in :ids group by v.id.targetId")
    List<VoteCountRow> countByTargets(@Param("type") TargetType type, @Param("ids") Collection<Long> ids);

    @Query("select v from Vote v where v.id.userId = :userId and v.id.targetType = :type and v.id.targetId in :ids")
    List<Vote> findUserVotes(@Param("userId") Long userId, @Param("type") TargetType type,
            @Param("ids") Collection<Long> ids);
}
