package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"key", "flights", "totalDurationSeconds"})
public record FlightStatisticsPeriodResponse(
        @Schema(description = "Group key: the weekday name, the hour number from 0 through 23, or the month "
                + "number from 1 through 12 in the caller's preferred timezone.")
        String key,
        @Schema(format = "int64", minimum = "0",
                description = "Number of matching flights in this group; 0 when none fall in the group.")
        Long flights,
        @Schema(format = "int64", minimum = "0",
                description = "Sum of durationSeconds in seconds for matching flights in this group; 0 when none "
                        + "fall in the group.")
        Long totalDurationSeconds) {
}
