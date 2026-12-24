package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Objects;

@Schema(requiredProperties = {"flightCount", "totalDurationSeconds", "averageDurationSeconds",
        "medianDurationSeconds", "totalTakeoffs", "totalLandings"})
public record FlightStatisticsSummaryResponse(
        @Schema(format = "int64", minimum = "0",
                description = "Number of matching flights; 0 when no flight matches.")
        Long flightCount,
        @Schema(format = "int64", minimum = "0",
                description = "Sum of durationSeconds in seconds over matching flights; 0 when no flight matches.")
        Long totalDurationSeconds,
        @Schema(format = "int64", minimum = "0",
                description = "Mean flight duration in seconds rounded half up; 0 when no flight matches.")
        Long averageDurationSeconds,
        @Schema(format = "int64", minimum = "0",
                description = "Median flight duration in seconds, the p50 percentile rounded half up; "
                        + "0 when no flight matches.")
        Long medianDurationSeconds,
        @Schema(format = "int64", minimum = "0",
                description = "Sum of takeoffLandingCount over matching flights; 0 when no flight matches.")
        Long totalTakeoffs,
        @Schema(format = "int64", minimum = "0",
                description = "Sum of takeoffLandingCount over matching flights, equal to totalTakeoffs because "
                        + "each flight has one shared count; 0 when no flight matches.")
        Long totalLandings) {
    private static final int MEDIAN_PERCENT = 50;

    public static FlightStatisticsSummaryResponse from(List<Flight> flights) {
        long count = flights.size();
        long total = flights.stream().mapToLong(flight -> flight.getDurationSeconds().longValue()).sum();
        long takeoffs = flights.stream().mapToLong(flight -> countOf(flight)).sum();
        long average = average(total, count);
        return new FlightStatisticsSummaryResponse(count, total, average,
                FlightStatisticsDurationDistributionResponse.percentile(sortedDurations(flights), MEDIAN_PERCENT),
                takeoffs, takeoffs);
    }

    static long average(long total, long count) {
        if (count == 0) {
            return 0;
        }
        return (total * 2 + count) / (count * 2);
    }

    static List<Integer> sortedDurations(List<Flight> flights) {
        return flights.stream().map(Flight::getDurationSeconds).filter(Objects::nonNull).sorted().toList();
    }

    private static long countOf(Flight flight) {
        return flight.getTakeoffLandingCount() == null ? 1 : flight.getTakeoffLandingCount();
    }
}
