package com.semiheren.lorecaravan.catalog.internal.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.semiheren.lorecaravan.catalog.internal.entity.Genre;

public interface GenreRepository extends JpaRepository<Genre, Short> {

    List<Genre> findAllByOrderByNameAsc();
}
