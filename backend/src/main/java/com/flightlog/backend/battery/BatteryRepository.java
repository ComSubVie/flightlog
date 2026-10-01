package com.flightlog.backend.battery;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BatteryRepository extends JpaRepository<Battery, Long> {
    @EntityGraph(attributePaths = "pilot")
    Page<Battery> findAll(Pageable pageable);

    @EntityGraph(attributePaths = "pilot")
    Optional<Battery> findWithPilotById(Long id);
}