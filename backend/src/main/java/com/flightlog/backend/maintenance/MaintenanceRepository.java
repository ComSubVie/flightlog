package com.flightlog.backend.maintenance;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MaintenanceRepository extends JpaRepository<MaintenanceEntry, Long> {
    @EntityGraph(attributePaths = "model")
    Page<MaintenanceEntry> findByModelId(Long modelId, Pageable pageable);

    @Query("select entry from MaintenanceEntry entry join fetch entry.model where entry.id in :ids")
    List<MaintenanceEntry> findWithModelsByIdIn(@Param("ids") Collection<Long> ids);

    Optional<MaintenanceEntry> findFirstByModelIdOrderByDateDescIdDesc(Long modelId);
}