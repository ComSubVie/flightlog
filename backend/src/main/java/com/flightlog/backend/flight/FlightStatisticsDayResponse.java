package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

@Schema(requiredProperties = {"date", "flights"})
public record FlightStatisticsDayResponse(
        @Schema(format = "date",
                description = "UTC calendar date in YYYY-MM-DD format for this timeline bucket.")
        LocalDate date,
        @Schema(format = "int64", minimum = "0",
                description = "Number of matching flights taking off on this UTC date; 0 for days without flights.")
        Long flights) {
}
