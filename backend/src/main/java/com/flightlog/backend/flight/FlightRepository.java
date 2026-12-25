package com.flightlog.backend.flight;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FlightRepository extends JpaRepository<Flight, Long>, JpaSpecificationExecutor<Flight> {
	@EntityGraph(attributePaths = {"pilot", "airfield", "model", "batteries"})
	List<Flight> findWithAssociationsByIdIn(Collection<Long> ids);

	@EntityGraph(attributePaths = {"pilot", "airfield", "model", "batteries"})
	Optional<Flight> findWithAssociationsById(Long id);

	@Query("select flight.pilot.id, count(flight), coalesce(sum(flight.durationSeconds), 0L), "
			+ "max(flight.takeoffAt) from Flight flight where flight.pilot.id in :pilotIds "
			+ "group by flight.pilot.id")
	List<Object[]> summarizeFlightsByPilotIds(@Param("pilotIds") Collection<Long> pilotIds);

	@Query("select flight.model.id, count(flight), coalesce(sum(flight.durationSeconds), 0L) "
			+ "from Flight flight where flight.model.id in :modelIds group by flight.model.id")
	List<Object[]> summarizeFlightsByModelIds(@Param("modelIds") Collection<Long> modelIds);

	@Query("select count(flight), coalesce(sum(flight.durationSeconds), 0L), max(flight.takeoffAt) "
			+ "from Flight flight where flight.pilot.id = :pilotId")
	List<Object[]> summarizeFlightsByPilotId(@Param("pilotId") Long pilotId);

	@Query("select count(flight), coalesce(sum(flight.durationSeconds), 0L) "
			+ "from Flight flight where flight.model.id = :modelId")
	List<Object[]> summarizeFlightsByModelId(@Param("modelId") Long modelId);
}
