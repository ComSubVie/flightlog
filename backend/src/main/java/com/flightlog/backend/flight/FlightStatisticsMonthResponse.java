package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"year", "month", "flights", "totalDurationSeconds"})
public record FlightStatisticsMonthResponse(
        @Schema(format = "int32", minimum = "1",
                description = "Calendar year of the month in the caller's preferred timezone; at least 1.")
        Integer year,
        @Schema(format = "int32", minimum = "1", maximum = "12",
                description = "Calendar month from 1 through 12 in the caller's preferred timezone.")
        Integer month,
        @Schema(format = "int64", minimum = "0",
                description = "Number of matching flights taking off in this month in the caller's preferred "
                        + "timezone; 0 for months without flights.")
        Long flights,
        @Schema(format = "int64", minimum = "0",
                description = "Sum of durationSeconds in seconds for matching flights in this month in the caller's "
                        + "preferred timezone; 0 for months without flights.")
        Long totalDurationSeconds) {
}
