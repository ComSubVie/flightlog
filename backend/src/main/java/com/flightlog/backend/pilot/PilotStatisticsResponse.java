package com.flightlog.backend.pilot;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"summary", "activity", "footprint"})
public record PilotStatisticsResponse(
        @Schema(description = "All-time flight summary for this pilot, calculated from UTC takeoff dates.")
        PilotStatisticsSummaryResponse summary,
        @Schema(description = "All-time UTC flight activity timeline, streaks, and busiest day for this pilot.")
        PilotStatisticsActivityResponse activity,
        @Schema(description = "All-time flight footprint for this pilot, with unreadable airfields grouped as one "
                + "hidden entry.")
        PilotStatisticsFootprintResponse footprint) {
}
