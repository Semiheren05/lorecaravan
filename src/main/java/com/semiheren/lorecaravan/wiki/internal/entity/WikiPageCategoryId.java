package com.semiheren.lorecaravan.wiki.internal.entity;

import java.io.Serializable;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public record WikiPageCategoryId(@Column(name = "page_id") Long pageId,
        @Column(name = "category_slug", length = 80) String categorySlug) implements Serializable {
}
