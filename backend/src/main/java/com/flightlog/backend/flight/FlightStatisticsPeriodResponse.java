package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"key", "flights", "totalDurationSeconds"})
public record FlightStatisticsPeriodResponse(
        @Schema(description = "Group key: the weekday name, the UTC hour number from 0 through 23, or the UTC "
                + "month number from 1 through 12.")
        String key,
        @Schema(format = "int64", minimum = "0",
                description = "Number of matching flights in this group; 0 when none fall in the group.")
        Long flights,
        @Schema(format = "int64", minimum = "0",
                description = "Sum of durationSeconds in seconds for matching flights in this group; 0 when none "
                        + "fall in the group.")
        Long totalDurationSeconds) {
}
