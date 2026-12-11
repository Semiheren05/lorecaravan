package com.semiheren.lorecaravan.engagement.internal.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.semiheren.lorecaravan.engagement.TargetType;
import com.semiheren.lorecaravan.engagement.internal.entity.Comment;

public interface CommentRepository extends JpaRepository<Comment, Long> {

    String TOP_LEVEL = " from Comment c where c.targetType = :type and c.targetId = :targetId and c.parentId is null "
            + "and (c.status = com.semiheren.lorecaravan.engagement.internal.entity.CommentStatus.VISIBLE "
            + "or (c.status = com.semiheren.lorecaravan.engagement.internal.entity.CommentStatus.DELETED and exists "
            + "(select 1 from Comment r where r.parentId = c.id and r.status = "
            + "com.semiheren.lorecaravan.engagement.internal.entity.CommentStatus.VISIBLE)))";

    /** Newest first. Deleted comments are kept (as placeholders) only while they still have visible replies. */
    @Query(value = "select c" + TOP_LEVEL + " order by c.createdAt desc, c.id desc",
            countQuery = "select count(c)" + TOP_LEVEL)
    Page<Comment> findTopLevel(@Param("type") TargetType type, @Param("targetId") Long targetId, Pageable pageable);

    @Query("select c from Comment c where c.parentId in :parentIds and c.status = "
            + "com.semiheren.lorecaravan.engagement.internal.entity.CommentStatus.VISIBLE "
            + "order by c.createdAt asc, c.id asc")
    List<Comment> findReplies(@Param("parentIds") Collection<Long> parentIds);

    @Query("select new com.semiheren.lorecaravan.engagement.internal.repository.CommentCountRow(c.targetId, count(c)) "
            + "from Comment c where c.targetType = :type and c.targetId in :ids and c.status = "
            + "com.semiheren.lorecaravan.engagement.internal.entity.CommentStatus.VISIBLE group by c.targetId")
    List<CommentCountRow> countVisible(@Param("type") TargetType type, @Param("ids") Collection<Long> ids);

    @Query("select count(c) from Comment c where c.targetType = :type and c.targetId = :targetId and c.status = "
            + "com.semiheren.lorecaravan.engagement.internal.entity.CommentStatus.VISIBLE")
    long countVisibleOf(@Param("type") TargetType type, @Param("targetId") Long targetId);
}
