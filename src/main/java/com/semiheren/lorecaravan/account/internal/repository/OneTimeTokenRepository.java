package com.semiheren.lorecaravan.account.internal.repository;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.semiheren.lorecaravan.account.internal.entity.OneTimeToken;
import com.semiheren.lorecaravan.account.internal.entity.TokenPurpose;

public interface OneTimeTokenRepository extends JpaRepository<OneTimeToken, Long> {

    @Query("select t from OneTimeToken t where t.tokenHash = :hash and t.purpose = :purpose")
    Optional<OneTimeToken> findByHashAndPurpose(@Param("hash") String hash, @Param("purpose") TokenPurpose purpose);

    /** Atomically marks a usable token as used; returns 1 only for the single caller that wins. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update OneTimeToken t set t.usedAt = :now where t.tokenHash = :hash and t.purpose = :purpose "
            + "and t.usedAt is null and t.expiresAt > :now")
    int markUsedIfUsable(@Param("hash") String hash, @Param("purpose") TokenPurpose purpose,
            @Param("now") Instant now);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update OneTimeToken t set t.usedAt = :now "
            + "where t.userId = :userId and t.purpose = :purpose and t.usedAt is null")
    int invalidateOutstanding(@Param("userId") Long userId, @Param("purpose") TokenPurpose purpose,
            @Param("now") Instant now);
}
