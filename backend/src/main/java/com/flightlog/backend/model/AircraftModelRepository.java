package com.flightlog.backend.model;

import java.util.Optional;
import java.util.List;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface AircraftModelRepository extends JpaRepository<AircraftModel, Long> {
    @EntityGraph(attributePaths = "pilots")
    Page<AircraftModel> findAll(Pageable pageable);

    @EntityGraph(attributePaths = "pilots")
    @Query("select model from AircraftModel model order by model.id")
    List<AircraftModel> findAllOrderedWithPilots();

    @EntityGraph(attributePaths = "pilots")
    Optional<AircraftModel> findWithPilotsById(Long id);

    @EntityGraph(attributePaths = "pilots")
    Page<AircraftModel> findDistinctByPilotsId(Long pilotId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select model from AircraftModel model order by model.id")
    List<AircraftModel> findAllForFlightWriteLock();
}