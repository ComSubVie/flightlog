package com.flightlog.backend.pilot;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"summary", "activity", "footprint"})
public record PilotStatisticsResponse(
        @Schema(description = "All-time flight summary for this pilot, calculated from takeoff dates in the caller's "
                + "preferred timezone.")
        PilotStatisticsSummaryResponse summary,
        @Schema(description = "All-time flight activity timeline, streaks, and busiest day for this pilot in the "
                + "caller's preferred timezone.")
        PilotStatisticsActivityResponse activity,
        @Schema(description = "All-time flight footprint for this pilot, with unreadable airfields grouped as one "
                + "hidden entry.")
        PilotStatisticsFootprintResponse footprint) {
}
