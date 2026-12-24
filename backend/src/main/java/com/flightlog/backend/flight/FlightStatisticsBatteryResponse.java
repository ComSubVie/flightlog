package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"batteryId", "name", "flights", "totalDurationSeconds"})
public record FlightStatisticsBatteryResponse(
        @Schema(format = "int64", minimum = "0",
                description = "Battery record ID.")
        Long batteryId,
        @Schema(description = "Battery name.")
        String name,
        @Schema(format = "int64", minimum = "0",
                description = "Number of matching flights that use this battery; at least 1.")
        Long flights,
        @Schema(format = "int64", minimum = "0",
                description = "Sum of durationSeconds in seconds for matching flights that use this battery.")
        Long totalDurationSeconds) {
}
