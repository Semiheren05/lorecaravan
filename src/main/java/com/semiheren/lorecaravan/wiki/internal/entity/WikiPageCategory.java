package com.semiheren.lorecaravan.wiki.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** A category of a page; rebuilt from the content of the current revision. */
@Entity
@Table(name = "wiki_page_categories")
public class WikiPageCategory {

    @EmbeddedId
    private WikiPageCategoryId id;

    @Column(name = "category_name", nullable = false, length = 80)
    private String categoryName;

    protected WikiPageCategory() {
    }

    public WikiPageCategory(Long pageId, String categorySlug, String categoryName) {
        this.id = new WikiPageCategoryId(pageId, categorySlug);
        this.categoryName = categoryName;
    }

    public WikiPageCategoryId getId() {
        return id;
    }

    public String getCategoryName() {
        return categoryName;
    }
}
