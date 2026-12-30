package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"candidateCount", "attemptedCount", "updatedCount", "skippedCount", "rateLimited"})
public record FlightWeatherBackfillResponse(
        @Schema(format = "int64", minimum = "0",
                description = "Number of eligible flights selected when the run started.")
        Long candidateCount,
        @Schema(format = "int64", minimum = "0",
                description = "Number of flights for which a weather suggestion request was started.")
        Long attemptedCount,
        @Schema(format = "int64", minimum = "0",
                description = "Number of flights where at least one missing weather or wind measurement field "
                        + "was filled.")
        Long updatedCount,
        @Schema(format = "int64", minimum = "0",
                description = "Number of attempted flights left unchanged because no usable suggestion value "
                        + "was available.")
        Long skippedCount,
        @Schema(description = "True when the provider rate limit stopped the run before all candidates were "
                + "attempted.")
        boolean rateLimited) {
}
