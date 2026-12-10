package com.semiheren.lorecaravan.catalog.internal.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.semiheren.lorecaravan.catalog.internal.entity.Tag;

public interface TagRepository extends JpaRepository<Tag, Long> {

    List<Tag> findAllBySlugIn(Collection<String> slugs);
}
