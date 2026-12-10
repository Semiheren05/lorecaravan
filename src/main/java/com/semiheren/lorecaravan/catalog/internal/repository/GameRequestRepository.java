package com.semiheren.lorecaravan.catalog.internal.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.semiheren.lorecaravan.catalog.internal.dto.MyGameRequestResponse;
import com.semiheren.lorecaravan.catalog.internal.entity.GameRequest;
import com.semiheren.lorecaravan.catalog.internal.entity.RequestStatus;

public interface GameRequestRepository extends JpaRepository<GameRequest, Long> {

    long countByRequesterIdAndCreatedAtAfter(Long requesterId, Instant after);

    long countByStatus(RequestStatus status);

    List<GameRequest> findByStatusOrderByCreatedAtAsc(RequestStatus status, Pageable pageable);

    /** Loads the request with a row lock, so concurrent approvals of the same request run one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from GameRequest r where r.id = :id")
    Optional<GameRequest> findByIdForUpdate(@Param("id") Long id);

    /** Conditional approval: affects 0 rows when the request is no longer PENDING (lost race). */
    @Modifying(flushAutomatically = true)
    @Query("update GameRequest r set r.status = com.semiheren.lorecaravan.catalog.internal.entity.RequestStatus.APPROVED, "
            + "r.reviewerId = :adminId, r.createdGameId = :gameId, r.reviewedAt = :now "
            + "where r.id = :id and r.status = com.semiheren.lorecaravan.catalog.internal.entity.RequestStatus.PENDING")
    int approveIfPending(@Param("id") Long id, @Param("adminId") Long adminId, @Param("gameId") Long gameId,
            @Param("now") Instant now);

    /** Conditional rejection: affects 0 rows when the request is no longer PENDING. */
    @Modifying(flushAutomatically = true)
    @Query("update GameRequest r set r.status = com.semiheren.lorecaravan.catalog.internal.entity.RequestStatus.REJECTED, "
            + "r.reviewerId = :adminId, r.reviewNote = :note, r.reviewedAt = :now "
            + "where r.id = :id and r.status = com.semiheren.lorecaravan.catalog.internal.entity.RequestStatus.PENDING")
    int rejectIfPending(@Param("id") Long id, @Param("adminId") Long adminId, @Param("note") String note,
            @Param("now") Instant now);

    /** Per-user advisory lock held until the end of the current transaction (serializes the daily-limit check). */
    @Query(value = "select 1 from (select pg_advisory_xact_lock(:userId)) l", nativeQuery = true)
    int lockUser(@Param("userId") long userId);

    @Query("select new com.semiheren.lorecaravan.catalog.internal.dto.MyGameRequestResponse(r.id, r.name, r.status, r.reviewNote, r.createdAt, g.slug) "
            + "from GameRequest r left join Game g on g.id = r.createdGameId "
            + "and g.status = com.semiheren.lorecaravan.catalog.internal.entity.GameStatus.PUBLISHED "
            + "where r.requesterId = :userId order by r.createdAt desc")
    List<MyGameRequestResponse> findMine(@Param("userId") Long userId);
}
