package com.semiheren.lorecaravan.catalog.internal.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.semiheren.lorecaravan.catalog.internal.entity.Platform;

public interface PlatformRepository extends JpaRepository<Platform, Short> {

    List<Platform> findAllByOrderByNameAsc();
}
