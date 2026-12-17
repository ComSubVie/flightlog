package com.flightlog.backend.pilot;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PilotImageRepository extends JpaRepository<PilotImage, Long> {
    @EntityGraph(attributePaths = "pilot")
    Page<PilotImage> findAll(Pageable pageable);

    Optional<PilotImage> findByPilotId(Long pilotId);

    void deleteByPilotId(Long pilotId);
}
