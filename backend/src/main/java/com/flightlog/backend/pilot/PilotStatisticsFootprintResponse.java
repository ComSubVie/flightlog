package com.flightlog.backend.pilot;

import com.flightlog.backend.flight.FlightStatisticsAirfieldRankingResponse;
import com.flightlog.backend.flight.FlightStatisticsRankingResponse;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"distinctModelCount", "distinctAirfieldCount", "mostUsedModel",
        "mostUsedAirfield", "totalTakeoffs", "totalLandings"})
public record PilotStatisticsFootprintResponse(
        @Schema(format = "int64", minimum = "0",
                description = "Number of distinct aircraft models in this pilot's recorded flights; 0 when none.")
        Long distinctModelCount,
        @Schema(format = "int64", minimum = "0",
                description = "Number of distinct readable airfields in this pilot's recorded flights, plus one "
                        + "combined hidden entry when any recorded flight uses an airfield the caller cannot read; "
                        + "0 when none.")
        Long distinctAirfieldCount,
        @Schema(types = {"object", "null"}, schemaResolution = Schema.SchemaResolution.INLINE,
                description = "Model with the most recorded flights for this pilot, ties broken by "
                        + "totalDurationSeconds descending and model ID ascending; null when the pilot has no "
                        + "recorded flights.")
        FlightStatisticsRankingResponse mostUsedModel,
        @Schema(types = {"object", "null"}, schemaResolution = Schema.SchemaResolution.INLINE,
                description = "Most-used airfield for this pilot, with unreadable airfields combined into one hidden "
                        + "entry that has null airfieldId and name and sorts last on ties; ties broken by "
                        + "totalDurationSeconds descending and readable airfield ID ascending; null when the pilot "
                        + "has no recorded flights.")
        FlightStatisticsAirfieldRankingResponse mostUsedAirfield,
        @Schema(format = "int64", minimum = "0",
                description = "Sum of takeoffLandingCount over this pilot's recorded flights; 0 when none.")
        Long totalTakeoffs,
        @Schema(format = "int64", minimum = "0",
                description = "Sum of takeoffLandingCount over this pilot's recorded flights because each flight "
                        + "has one shared takeoff and landing count; 0 when none.")
        Long totalLandings) {
}
