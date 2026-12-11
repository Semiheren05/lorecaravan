package com.semiheren.lorecaravan.catalog.internal.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Admin form for adding a character class. Mutable so that a malformed number becomes a field error. */
public class ClassForm {

    @NotBlank(message = "{validation.required}")
    @Size(max = 80, message = "{validation.class.name.size}")
    private String name;

    @Size(max = 60, message = "{validation.class.slug.size}")
    private String slug;

    @Min(value = 0, message = "{validation.class.order.range}")
    @Max(value = 10000, message = "{validation.class.order.range}")
    private Integer sortOrder = 0;

    public ClassForm() {
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }
    public Integer getSortOrder() { return sortOrder; }
    public void setSortOrder(Integer sortOrder) { this.sortOrder = sortOrder; }
}
