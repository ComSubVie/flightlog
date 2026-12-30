package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"eligibleFlightCount"})
public record FlightWeatherBackfillPreviewResponse(
        @Schema(format = "int64", minimum = "0",
                description = "Number of flights with at least one missing weather or wind measurement field "
                        + "at the time of the request.")
        Long eligibleFlightCount) {
}
