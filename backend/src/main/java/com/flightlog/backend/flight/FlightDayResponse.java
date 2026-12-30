package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;

@Schema(requiredProperties = {"date", "airfieldId", "airfieldName", "flightCount", "totalDurationSeconds",
        "firstTakeoffAt", "lastLandingAt"})
public record FlightDayResponse(
        @Schema(description = "UTC takeoff date shared by every flight in this flying-day group.")
        LocalDate date,
        @Schema(types = {"integer", "null"}, format = "int64",
                description = "Readable airfield ID for this flying-day group; null only for the combined "
                        + "hidden-airfield group on the same UTC date.")
        Long airfieldId,
        @Schema(types = {"string", "null"},
                description = "Readable airfield name for this flying-day group; null only for the combined "
                        + "hidden-airfield group on the same UTC date.")
        String airfieldName,
        @Schema(format = "int64", minimum = "0",
                description = "Number of matching flights in this UTC date and airfield group; each flight counts "
                        + "once regardless of batteries or takeoff/landing count, and the value is never 0 because "
                        + "a day without matching flights has no group.")
        Long flightCount,
        @Schema(format = "int64", minimum = "0",
                description = "Sum of durationSeconds in seconds for matching flights in this UTC date and airfield "
                        + "group; each flight counts once regardless of batteries or takeoff/landing count, and the "
                        + "value is never 0 because every group has at least one flight.")
        Long totalDurationSeconds,
        @Schema(description = "Earliest takeoffAt instant in UTC among the matching flights in this UTC date and "
                + "airfield group; every group has at least one flight.")
        Instant firstTakeoffAt,
        @Schema(description = "Latest takeoffAt plus durationSeconds instant in UTC among the matching flights in "
                + "this UTC date and airfield group; every group has at least one flight.")
        Instant lastLandingAt) {
}
