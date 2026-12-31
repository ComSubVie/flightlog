package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(requiredProperties = {"year", "flights", "totalDurationSeconds", "months"})
public record FlightStatisticsYearResponse(
        @Schema(format = "int32", minimum = "1",
                description = "Calendar year in the caller's preferred timezone; at least 1.")
        Integer year,
        @Schema(format = "int64", minimum = "0",
                description = "Number of matching flights taking off in this year in the caller's preferred timezone; "
                        + "0 for years without flights.")
        Long flights,
        @Schema(format = "int64", minimum = "0",
                description = "Sum of durationSeconds in seconds for matching flights in this year in the caller's "
                        + "preferred timezone; 0 for years without flights.")
        Long totalDurationSeconds,
        @Schema(description = "Always twelve entries for months 1 through 12 in order in the caller's preferred "
                + "timezone, with 0 values for months without flights.")
        List<FlightStatisticsMonthResponse> months) {
}
