package com.flightlog.backend.model;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"pilotId", "name", "flights"})
public record ModelStatisticsPilotFlightsResponse(
        @Schema(format = "int64", description = "Pilot ID.")
        Long pilotId,
        @Schema(description = "Pilot name.")
        String name,
        @Schema(format = "int64", minimum = "0",
                description = "Number of recorded flights for this pilot on this model; 0 when the pilot is "
                        + "currently associated and has no recorded flight.")
        Long flights) {
}
