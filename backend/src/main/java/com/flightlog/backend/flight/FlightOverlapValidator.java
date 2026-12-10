package com.flightlog.backend.flight;

import com.flightlog.backend.common.web.ApiException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Validates the half-open time intervals occupied by flights of each aircraft model. */
public final class FlightOverlapValidator {
    private FlightOverlapValidator() {
    }

    public static boolean hasOverlap(List<FlightInterval> intervals) {
        Map<String, List<FlightInterval>> byModel = new HashMap<>();
        for (FlightInterval interval : intervals) {
            byModel.computeIfAbsent(interval.modelKey(), ignored -> new ArrayList<>()).add(interval);
        }
        for (List<FlightInterval> modelFlights : byModel.values()) {
            modelFlights.sort(Comparator.comparing(FlightInterval::takeoffAt));
            FlightInterval furthestEnd = null;
            for (FlightInterval current : modelFlights) {
                if (furthestEnd != null
                        && Duration.between(furthestEnd.takeoffAt(), current.takeoffAt())
                                .compareTo(Duration.ofSeconds(furthestEnd.durationSeconds())) < 0) {
                    return true;
                }
                furthestEnd = current;
            }
        }
        return false;
    }

    public static void requireNoOverlap(List<FlightInterval> intervals) {
        if (hasOverlap(intervals)) {
            throw ApiException.conflict("The aircraft model is already flying during this interval");
        }
    }

    static void requireNoOverlapForFlights(List<Flight> flights, Flight existing, Flight candidate) {
        List<FlightInterval> intervals = flights.stream()
                .filter(flight -> existing == null || !flight.getId().equals(existing.getId()))
                .map(FlightOverlapValidator::interval)
                .collect(Collectors.toCollection(ArrayList::new));
        intervals.add(interval(candidate));
        requireNoOverlap(intervals);
    }

    private static FlightInterval interval(Flight flight) {
        return new FlightInterval(String.valueOf(flight.getId()),
                String.valueOf(flight.getModel().getId()), flight.getTakeoffAt(), flight.getDurationSeconds());
    }

    public record FlightInterval(String identity, String modelKey, Instant takeoffAt, int durationSeconds) {
    }
}
