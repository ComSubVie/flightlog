package com.flightlog.backend.model;

import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.pilot.Pilot;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Schema(requiredProperties = {"averageDurationSeconds", "firstFlightDate", "lastFlightDate", "pilotFlights"})
public record ModelStatisticsSummaryResponse(
        @Schema(format = "int64", minimum = "0",
                description = "Mean durationSeconds per recorded flight for this model, rounded half up to the "
                        + "nearest whole second; 0 when the model has no recorded flights.")
        Long averageDurationSeconds,
        @Schema(types = {"string", "null"}, format = "date",
                description = "Date of the earliest recorded flight for this model in the caller's preferred "
                        + "timezone, or null when the model has no recorded flights.")
        LocalDate firstFlightDate,
        @Schema(types = {"string", "null"}, format = "date",
                description = "Date of the latest recorded flight for this model in the caller's preferred timezone, "
                        + "or null when the model has no recorded flights.")
        LocalDate lastFlightDate,
        @Schema(description = "One entry for every pilot who is currently associated with this model or has at "
                + "least one recorded flight on this model, sorted by flights descending and pilot ID ascending; "
                + "current associated pilots with no recorded flights appear with flights 0.")
        List<ModelStatisticsPilotFlightsResponse> pilotFlights) {
    public static List<ModelStatisticsPilotFlightsResponse> pilotFlightRows(List<Flight> flights,
            Collection<Pilot> associatedPilots) {
        Map<Long, String> names = new HashMap<>();
        Map<Long, Long> counts = new HashMap<>();
        for (Pilot pilot : associatedPilots) {
            names.put(pilot.getId(), pilot.getName());
            counts.putIfAbsent(pilot.getId(), 0L);
        }
        for (Flight flight : flights) {
            Long pilotId = flight.getPilot().getId();
            names.putIfAbsent(pilotId, flight.getPilot().getName());
            counts.merge(pilotId, 1L, Long::sum);
        }
        return counts.entrySet().stream()
                .map(entry -> new ModelStatisticsPilotFlightsResponse(entry.getKey(),
                        names.get(entry.getKey()), entry.getValue()))
                .sorted(Comparator
                        .comparing(ModelStatisticsPilotFlightsResponse::flights, Comparator.reverseOrder())
                        .thenComparing(ModelStatisticsPilotFlightsResponse::pilotId))
                .toList();
    }
}
