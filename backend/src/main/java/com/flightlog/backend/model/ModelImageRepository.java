package com.flightlog.backend.model;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ModelImageRepository extends JpaRepository<ModelImage, Long> {
    Optional<ModelImage> findByModelId(Long modelId);

    void deleteByModelId(Long modelId);
}
