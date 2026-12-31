package com.flightlog.backend.pilot;

import com.flightlog.backend.flight.FlightStatisticsDayResponse;
import com.flightlog.backend.flight.FlightStatisticsMonthResponse;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.jspecify.annotations.Nullable;

@Schema(requiredProperties = {"monthly", "daily", "longestStreakDays", "latestStreakDays", "busiestDay"})
public record PilotStatisticsActivityResponse(
        @Schema(description = "One entry for every calendar month in the caller's preferred timezone from the "
                + "earliest to the latest recorded flight month for this pilot inclusive, sorted by year and "
                + "month ascending, with zero-flight months included; empty when the pilot has no recorded "
                + "flights.")
        List<FlightStatisticsMonthResponse> monthly,
        @Schema(description = "One entry for every calendar date in the caller's preferred timezone from the "
                + "earliest to the latest recorded flight date for this pilot inclusive, sorted by date "
                + "ascending, with zero-flight days included; empty when the pilot has no recorded flights.")
        List<FlightStatisticsDayResponse> daily,
        @Schema(format = "int32", minimum = "0",
                description = "Longest run of consecutive calendar dates in the caller's preferred timezone with at "
                        + "least one recorded flight for this pilot; 0 when the pilot has no recorded flights.")
        Integer longestStreakDays,
        @Schema(format = "int32", minimum = "0",
                description = "Length of the consecutive-day run in the caller's preferred timezone ending on the last "
                        + "recorded flight date for this pilot; 0 when the pilot has no recorded flights.")
        Integer latestStreakDays,
        @Schema(types = {"object", "null"},
                description = "Date in the caller's preferred timezone with the most recorded flights for this "
                        + "pilot, choosing the earliest date on a tie; null when the pilot has no recorded "
                        + "flights.")
        @Nullable
        FlightStatisticsDayResponse busiestDay) {
}
