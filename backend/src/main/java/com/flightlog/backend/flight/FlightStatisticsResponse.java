package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Set;

@Schema(requiredProperties = {"summary", "timeline", "durationDistribution", "timePatterns", "rankings",
        "batteryUsage", "yearOverYear"})
public record FlightStatisticsResponse(
        @Schema(description = "Headline totals for the matching flights: flight count, total, average, median, "
                + "takeoffs, and landings.")
        FlightStatisticsSummaryResponse summary,
        @Schema(description = "Graphical flight timeline with zero-filled UTC daily and monthly buckets.")
        FlightStatisticsTimelineResponse timeline,
        @Schema(description = "Eight fixed duration histogram buckets and duration percentiles in seconds.")
        FlightStatisticsDurationDistributionResponse durationDistribution,
        @Schema(description = "Fixed UTC weekday, hour-of-day, and month groups with zero-filled entries.")
        FlightStatisticsTimePatternsResponse timePatterns,
        @Schema(description = "Pilot, model, and airfield rankings; airfields the caller cannot read are grouped "
                + "as one hidden entry.")
        FlightStatisticsRankingsResponse rankings,
        @Schema(description = "Battery pack totals and per-battery flight counts and time in seconds.")
        FlightStatisticsBatteryUsageResponse batteryUsage,
        @Schema(description = "Zero-filled UTC year totals with twelve months each.")
        FlightStatisticsYearOverYearResponse yearOverYear) {
    public static FlightStatisticsResponse from(List<Flight> flights, Set<Long> hiddenAirfieldIds) {
        return new FlightStatisticsResponse(
                FlightStatisticsSummaryResponse.from(flights),
                FlightStatisticsTimelineResponse.from(flights),
                FlightStatisticsDurationDistributionResponse.from(flights),
                FlightStatisticsTimePatternsResponse.from(flights),
                FlightStatisticsRankingsResponse.from(flights, hiddenAirfieldIds),
                FlightStatisticsBatteryUsageResponse.from(flights),
                FlightStatisticsYearOverYearResponse.from(flights));
    }

    public static FlightStatisticsResponse empty() {
        return from(List.of(), Set.of());
    }
}
