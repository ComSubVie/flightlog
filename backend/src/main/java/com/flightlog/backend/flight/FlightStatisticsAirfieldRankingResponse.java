package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"airfieldId", "name", "flights", "totalDurationSeconds"})
public record FlightStatisticsAirfieldRankingResponse(
        @Schema(types = {"integer", "null"}, format = "int64",
                description = "Readable airfield ID; null only for the combined hidden-airfield entry.")
        Long airfieldId,
        @Schema(types = {"string", "null"},
                description = "Readable airfield name; null only for the combined hidden-airfield entry.")
        String name,
        @Schema(format = "int64", minimum = "0",
                description = "Number of matching flights at this airfield, or at every unreadable airfield for the "
                        + "hidden entry; at least 1.")
        Long flights,
        @Schema(format = "int64", minimum = "0",
                description = "Sum of durationSeconds in seconds for matching flights at this airfield, or at every "
                        + "unreadable airfield for the hidden entry.")
        Long totalDurationSeconds) {
}
