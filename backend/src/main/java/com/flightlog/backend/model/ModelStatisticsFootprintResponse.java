package com.flightlog.backend.model;

import com.flightlog.backend.flight.FlightStatisticsAirfieldRankingResponse;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

@Schema(requiredProperties = {"airfields", "averageBatteryPacksPerFlight", "averageTakeoffsPerFlight",
        "averageLandingsPerFlight"})
public record ModelStatisticsFootprintResponse(
        @Schema(description = "Readable airfields used by this model's recorded flights, plus one combined hidden "
                + "entry with null airfieldId and name when any recorded flight uses an airfield the caller cannot "
                + "read, sorted by flights descending, totalDurationSeconds descending, and readable airfield ID "
                + "ascending with the hidden entry last on ties; empty when the model has no recorded flights.")
        List<FlightStatisticsAirfieldRankingResponse> airfields,
        @Schema(minimum = "0",
                description = "Mean number of distinct batteries per recorded flight for this model, rounded half "
                        + "up to two decimal places; 0 when the model has no recorded flights.")
        BigDecimal averageBatteryPacksPerFlight,
        @Schema(minimum = "0",
                description = "Mean takeoffLandingCount per recorded flight for this model, rounded half up to two "
                        + "decimal places; 0 when the model has no recorded flights.")
        BigDecimal averageTakeoffsPerFlight,
        @Schema(minimum = "0",
                description = "Mean landing count per recorded flight for this model, equal to "
                        + "averageTakeoffsPerFlight, rounded half up to two decimal places; 0 when the model has no "
                        + "recorded flights.")
        BigDecimal averageLandingsPerFlight) {
}
