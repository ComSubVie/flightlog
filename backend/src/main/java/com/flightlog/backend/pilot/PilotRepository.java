package com.flightlog.backend.pilot;

import java.util.Optional;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PilotRepository extends JpaRepository<Pilot, Long> {
    boolean existsByRegistration(String registration);

    Page<Pilot> findAll(Pageable pageable);

    @EntityGraph(attributePaths = "managers")
    Optional<Pilot> findWithManagersById(Long id);

    @EntityGraph(attributePaths = "managers")
    List<Pilot> findWithManagersByIdIn(Collection<Long> ids);

    @EntityGraph(attributePaths = "managers")
    @Query("select pilot from Pilot pilot join pilot.managers manager where manager.id = :managerId")
    List<Pilot> findManagedByManagerId(@Param("managerId") Long managerId);
}