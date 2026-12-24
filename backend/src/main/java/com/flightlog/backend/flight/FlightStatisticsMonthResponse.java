package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"year", "month", "flights", "totalDurationSeconds"})
public record FlightStatisticsMonthResponse(
        @Schema(format = "int32", minimum = "1",
                description = "UTC calendar year of the month; at least 1.")
        Integer year,
        @Schema(format = "int32", minimum = "1", maximum = "12",
                description = "UTC calendar month from 1 through 12.")
        Integer month,
        @Schema(format = "int64", minimum = "0",
                description = "Number of matching flights taking off in this UTC month; 0 for months without "
                        + "flights.")
        Long flights,
        @Schema(format = "int64", minimum = "0",
                description = "Sum of durationSeconds in seconds for matching flights in this UTC month; "
                        + "0 for months without flights.")
        Long totalDurationSeconds) {
}
