package com.nasrotech.exposphere.repositories;

import com.nasrotech.exposphere.entities.MediaAsset;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MediaAssetRepository extends JpaRepository<MediaAsset, Long> {

    Optional<MediaAsset> findByFileKey(String fileKey);

    /** Search by original name, alt text or caption (case-insensitive, the text taken literally). */
    @Query("SELECT m FROM MediaAsset m WHERE :q IS NULL OR lower(m.originalName) LIKE :q ESCAPE '\\' "
            + "OR lower(m.altText) LIKE :q ESCAPE '\\' OR lower(m.caption) LIKE :q ESCAPE '\\'")
    Page<MediaAsset> search(@Param("q") String likePattern, Pageable pageable);
}
