package com.flightlog.backend.pilot;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

@Schema(requiredProperties = {"averageDurationSeconds", "firstFlightDate", "lastFlightDate", "currentYear",
        "currentYearFlightCount"})
public record PilotStatisticsSummaryResponse(
        @Schema(format = "int64", minimum = "0",
                description = "Mean durationSeconds per recorded flight for this pilot, rounded half up to the "
                        + "nearest whole second; 0 when the pilot has no recorded flights.")
        Long averageDurationSeconds,
        @Schema(types = {"string", "null"}, format = "date",
                description = "Date of the earliest recorded flight for this pilot in the caller's preferred "
                        + "timezone, or null when the pilot has no recorded flights.")
        LocalDate firstFlightDate,
        @Schema(types = {"string", "null"}, format = "date",
                description = "Date of the latest recorded flight for this pilot in the caller's preferred timezone, "
                        + "or null when the pilot has no recorded flights.")
        LocalDate lastFlightDate,
        @Schema(format = "int32", minimum = "1",
                description = "Calendar year of the server clock in the caller's preferred timezone when the "
                        + "statistics were calculated.")
        Integer currentYear,
        @Schema(format = "int64", minimum = "0",
                description = "Number of recorded flights for this pilot whose takeoffAt date in the caller's "
                        + "preferred timezone is in currentYear; 0 when none.")
        Long currentYearFlightCount) {
}
