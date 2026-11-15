package com.flightlog.backend.model;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AircraftModelRepository extends JpaRepository<AircraftModel, Long> {
    @EntityGraph(attributePaths = "pilots")
    Page<AircraftModel> findAll(Pageable pageable);

    @EntityGraph(attributePaths = "pilots")
    Optional<AircraftModel> findWithPilotsById(Long id);

    @EntityGraph(attributePaths = "pilots")
    Page<AircraftModel> findDistinctByPilotsId(Long pilotId, Pageable pageable);
}