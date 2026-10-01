package com.flightlog.backend.maintenance;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MaintenanceRepository extends JpaRepository<MaintenanceEntry, Long> {
    @EntityGraph(attributePaths = "model")
    Page<MaintenanceEntry> findByModelId(Long modelId, Pageable pageable);
}