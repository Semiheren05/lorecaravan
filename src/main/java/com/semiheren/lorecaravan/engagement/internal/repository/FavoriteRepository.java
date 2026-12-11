package com.semiheren.lorecaravan.engagement.internal.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.semiheren.lorecaravan.engagement.TargetType;
import com.semiheren.lorecaravan.engagement.internal.entity.Favorite;
import com.semiheren.lorecaravan.engagement.internal.entity.FavoriteId;

public interface FavoriteRepository extends JpaRepository<Favorite, FavoriteId> {

    @Modifying
    @Query(value = "insert into favorites (user_id, target_type, target_id) values (:userId, :type, :targetId) "
            + "on conflict do nothing", nativeQuery = true)
    int insertIgnore(@Param("userId") Long userId, @Param("type") String type, @Param("targetId") Long targetId);

    @Modifying
    @Query("delete from Favorite f where f.id.userId = :userId and f.id.targetType = :type and f.id.targetId = :targetId")
    int deleteFavorite(@Param("userId") Long userId, @Param("type") TargetType type,
            @Param("targetId") Long targetId);

    @Query("select f.id.targetId from Favorite f where f.id.userId = :userId and f.id.targetType = :type "
            + "and f.id.targetId in :ids")
    List<Long> findTargetIds(@Param("userId") Long userId, @Param("type") TargetType type,
            @Param("ids") Collection<Long> ids);

    @Query(value = "select f from Favorite f where f.id.userId = :userId order by f.createdAt desc, f.id.targetId desc",
            countQuery = "select count(f) from Favorite f where f.id.userId = :userId")
    Page<Favorite> findPageByUser(@Param("userId") Long userId, Pageable pageable);
}
