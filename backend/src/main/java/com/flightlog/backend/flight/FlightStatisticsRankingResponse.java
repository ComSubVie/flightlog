package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"id", "name", "flights", "totalDurationSeconds"})
public record FlightStatisticsRankingResponse(
        @Schema(format = "int64", minimum = "0",
                description = "Pilot or model record ID.")
        Long id,
        @Schema(description = "Pilot or model name.")
        String name,
        @Schema(format = "int64", minimum = "0",
                description = "Number of matching flights for this pilot or model; at least 1.")
        Long flights,
        @Schema(format = "int64", minimum = "0",
                description = "Sum of durationSeconds in seconds for this pilot or model's matching flights; "
                        + "0 when all matching flights have 0 duration.")
        Long totalDurationSeconds) {
}
