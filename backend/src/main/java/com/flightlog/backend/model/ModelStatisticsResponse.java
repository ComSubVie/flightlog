package com.flightlog.backend.model;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"summary", "activity", "footprint"})
public record ModelStatisticsResponse(
        @Schema(description = "All-time flight summary for this model, calculated from UTC takeoff dates.")
        ModelStatisticsSummaryResponse summary,
        @Schema(description = "All-time UTC flight activity and maintenance data for this model.")
        ModelStatisticsActivityResponse activity,
        @Schema(description = "All-time flight footprint for this model, with unreadable airfields grouped as one "
                + "hidden entry.")
        ModelStatisticsFootprintResponse footprint) {
}
