package com.flightlog.backend.model;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ModelImageRepository extends JpaRepository<ModelImage, Long> {
    @EntityGraph(attributePaths = "model")
    Page<ModelImage> findAll(Pageable pageable);

    Optional<ModelImage> findByModelId(Long modelId);

    void deleteByModelId(Long modelId);
}
