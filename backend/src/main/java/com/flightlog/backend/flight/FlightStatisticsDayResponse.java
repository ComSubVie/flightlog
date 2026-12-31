package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

@Schema(requiredProperties = {"date", "flights"})
public record FlightStatisticsDayResponse(
        @Schema(format = "date",
                description = "Calendar date in YYYY-MM-DD format in the caller's preferred timezone for this "
                        + "timeline bucket.")
        LocalDate date,
        @Schema(format = "int64", minimum = "0",
                description = "Number of matching flights taking off on this date in the caller's preferred timezone; "
                        + "0 for days without flights.")
        Long flights) {
}
