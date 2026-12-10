package com.semiheren.lorecaravan.shared.media;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MediaRepository extends JpaRepository<Media, Long> {

    Optional<Media> findByStorageKey(String storageKey);

    @Query("select m from Media m where m.id in :ids")
    List<Media> findAllByIdIn(@Param("ids") Collection<Long> ids);
}
