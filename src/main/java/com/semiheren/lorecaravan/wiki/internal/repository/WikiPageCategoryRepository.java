package com.semiheren.lorecaravan.wiki.internal.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.semiheren.lorecaravan.wiki.internal.entity.WikiPageCategory;
import com.semiheren.lorecaravan.wiki.internal.entity.WikiPageCategoryId;

public interface WikiPageCategoryRepository extends JpaRepository<WikiPageCategory, WikiPageCategoryId> {

    @Modifying(flushAutomatically = true)
    @Query("delete from WikiPageCategory c where c.id.pageId = :pageId")
    int deleteForPage(@Param("pageId") Long pageId);
}
