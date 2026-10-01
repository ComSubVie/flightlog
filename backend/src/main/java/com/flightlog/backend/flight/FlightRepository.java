package com.flightlog.backend.flight;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.EntityGraph;

public interface FlightRepository extends JpaRepository<Flight, Long>, JpaSpecificationExecutor<Flight> {
	@EntityGraph(attributePaths = {"pilot", "airfield", "model", "batteries"})
	List<Flight> findWithAssociationsByIdIn(Collection<Long> ids);

	@EntityGraph(attributePaths = {"pilot", "airfield", "model", "batteries"})
	Optional<Flight> findWithAssociationsById(Long id);
}