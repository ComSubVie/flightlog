package com.flightlog.backend.battery;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface BatteryRepository extends JpaRepository<Battery, Long> {
    @Override
    @EntityGraph(attributePaths = "pilots")
    List<Battery> findAll();

    @EntityGraph(attributePaths = "pilots")
    Page<Battery> findAll(Pageable pageable);

    @EntityGraph(attributePaths = "pilots")
    Page<Battery> findByNameContainingIgnoreCase(String name, Pageable pageable);

    @EntityGraph(attributePaths = "pilots")
    List<Battery> findByNameContainingIgnoreCase(String name);

    @EntityGraph(attributePaths = "pilots")
    @Query("select battery from Battery battery")
    List<Battery> findAllWithPilots();

    @EntityGraph(attributePaths = "pilots")
    Optional<Battery> findWithPilotsById(Long id);

    @EntityGraph(attributePaths = "pilots")
    List<Battery> findWithPilotsByIdIn(Collection<Long> ids);
}
