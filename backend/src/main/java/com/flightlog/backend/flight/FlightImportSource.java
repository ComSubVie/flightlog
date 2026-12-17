package com.flightlog.backend.flight;

import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.airfield.AirfieldRepository;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.battery.BatteryRepository;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.model.AircraftModelRepository;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotRepository;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Provides stable-key lookup and eagerly loaded flight associations for import planning. */
@Component
final class FlightImportSource {
    private final FlightRepository flights;
    private final PilotRepository pilots;
    private final AircraftModelRepository models;
    private final AirfieldRepository airfields;
    private final BatteryRepository batteries;

    FlightImportSource(FlightRepository flights, PilotRepository pilots, AircraftModelRepository models,
            AirfieldRepository airfields, BatteryRepository batteries) {
        this.flights = flights;
        this.pilots = pilots;
        this.models = models;
        this.airfields = airfields;
        this.batteries = batteries;
    }

    void lockFlightWrites() {
        models.findAllForFlightWriteLock();
    }

    void validateResultingIntervals(Map<String, Flight> existingFlights, Set<String> incomingKeys, List<Flight> removed,
            List<FlightImportPlanner.PlannedFlight> incoming) {
        Set<String> removedKeys = removed.stream().map(Flight::getTransferKey)
                .collect(Collectors.toSet());
        List<FlightOverlapValidator.FlightInterval> resulting = existingFlights.entrySet().stream()
                .filter(entry -> !incomingKeys.contains(entry.getKey()))
                .filter(entry -> !removedKeys.contains(entry.getKey()))
                .map(Map.Entry::getValue)
                .map(flight -> new FlightOverlapValidator.FlightInterval(flight.getTransferKey(),
                        flight.getModel().getTransferKey(), flight.getTakeoffAt(), flight.getDurationSeconds()))
                .collect(Collectors.toCollection(java.util.ArrayList::new));
        incoming.forEach(item -> resulting.add(new FlightOverlapValidator.FlightInterval(item.data().key(),
                item.model().getTransferKey(), item.data().takeoffAt(), item.data().durationSeconds())));
        FlightOverlapValidator.requireNoOverlap(resulting);
    }

    ReferenceIndex referenceIndex() {
        return new ReferenceIndex(index(pilots.findAll(), Pilot::getTransferKey),
                index(models.findAll(), AircraftModel::getTransferKey),
                index(airfields.findAll(), Airfield::getTransferKey),
                index(batteries.findAllWithPilots(), Battery::getTransferKey),
                index(loadedFlights(), Flight::getTransferKey));
    }

    List<Flight> loadedFlights() {
        List<Long> ids = flights.findAll().stream().map(Flight::getId).toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, Flight> withEdges = flights.findWithAssociationsByIdIn(ids).stream()
                .collect(Collectors.toMap(Flight::getId, Function.identity()));
        return ids.stream().map(withEdges::get).filter(java.util.Objects::nonNull).toList();
    }

    Flight save(Flight flight) {
        return flights.save(flight);
    }

    void remove(List<Flight> removed) {
        flights.deleteAllInBatch(removed);
    }

    private <T> Map<String, T> index(List<T> resources, Function<T, String> key) {
        return resources.stream().collect(Collectors.toMap(key, Function.identity()));
    }

    record ReferenceIndex(
            Map<String, Pilot> pilots,
            Map<String, AircraftModel> models,
            Map<String, Airfield> airfields,
            Map<String, Battery> batteries,
            Map<String, Flight> flights) {
    }
}
