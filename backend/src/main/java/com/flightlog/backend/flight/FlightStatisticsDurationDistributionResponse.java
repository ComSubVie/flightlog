package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.ArrayList;
import java.util.List;

@Schema(requiredProperties = {"histogram", "shortestDurationSeconds", "longestDurationSeconds", "p10Seconds",
        "p25Seconds", "p50Seconds", "p75Seconds", "p90Seconds"})
public record FlightStatisticsDurationDistributionResponse(
        @Schema(description = "Always eight duration buckets in ascending order, from 0 seconds to the open-ended "
                + "final bucket; all buckets are present with 0 flights when no flight matches.")
        List<FlightStatisticsDurationBucketResponse> histogram,
        @Schema(format = "int64", minimum = "0",
                description = "Minimum stored durationSeconds over matching flights; 0 when no flight matches.")
        Long shortestDurationSeconds,
        @Schema(format = "int64", minimum = "0",
                description = "Maximum stored durationSeconds over matching flights; 0 when no flight matches.")
        Long longestDurationSeconds,
        @Schema(format = "int64", minimum = "0",
                description = "Tenth percentile of stored durationSeconds in seconds, interpolated at index "
                        + "(n - 1) * 0.10 and rounded half up; 0 when no flight matches.")
        Long p10Seconds,
        @Schema(format = "int64", minimum = "0",
                description = "Twenty-fifth percentile of stored durationSeconds in seconds, interpolated at index "
                        + "(n - 1) * 0.25 and rounded half up; 0 when no flight matches.")
        Long p25Seconds,
        @Schema(format = "int64", minimum = "0",
                description = "Fiftieth percentile of stored durationSeconds in seconds, interpolated at index "
                        + "(n - 1) * 0.50 and rounded half up; 0 when no flight matches.")
        Long p50Seconds,
        @Schema(format = "int64", minimum = "0",
                description = "Seventy-fifth percentile of stored durationSeconds in seconds, interpolated at index "
                        + "(n - 1) * 0.75 and rounded half up; 0 when no flight matches.")
        Long p75Seconds,
        @Schema(format = "int64", minimum = "0",
                description = "Ninetieth percentile of stored durationSeconds in seconds, interpolated at index "
                        + "(n - 1) * 0.90 and rounded half up; 0 when no flight matches.")
        Long p90Seconds) {
    private static final int PERCENT = 100;
    private static final int P10 = 10;
    private static final int P25 = 25;
    private static final int P50 = 50;
    private static final int P75 = 75;
    private static final int P90 = 90;
    private static final long[] BUCKET_MINIMUMS = {0, 60, 120, 300, 600, 900, 1800, 3600};
    private static final String[] BUCKET_LABELS = {"Under 1 min", "1 to under 2 min", "2 to under 5 min",
        "5 to under 10 min", "10 to under 15 min", "15 to under 30 min", "30 to under 60 min", "60 min or more"};

    public static FlightStatisticsDurationDistributionResponse from(List<Flight> flights) {
        List<Integer> sorted = FlightStatisticsSummaryResponse.sortedDurations(flights);
        long shortest = sorted.isEmpty() ? 0 : sorted.get(0);
        long longest = sorted.isEmpty() ? 0 : sorted.get(sorted.size() - 1);
        return new FlightStatisticsDurationDistributionResponse(histogram(flights), shortest, longest,
                percentile(sorted, P10), percentile(sorted, P25), percentile(sorted, P50), percentile(sorted, P75),
                percentile(sorted, P90));
    }

    static long percentile(List<Integer> sorted, int percent) {
        if (sorted.isEmpty()) {
            return 0;
        }
        long numerator = (long) (sorted.size() - 1) * percent;
        int lowerIndex = (int) (numerator / PERCENT);
        int upperIndex = (int) Math.min(sorted.size() - 1, lowerIndex + 1);
        long lower = sorted.get(lowerIndex);
        long remainder = numerator % PERCENT;
        long scaled = lower * PERCENT + (sorted.get(upperIndex) - lower) * remainder;
        return (scaled * 2 + PERCENT) / (PERCENT * 2L);
    }

    private static List<FlightStatisticsDurationBucketResponse> histogram(List<Flight> flights) {
        long[] counts = new long[BUCKET_MINIMUMS.length];
        for (Flight flight : flights) {
            counts[bucketIndex(flight.getDurationSeconds())]++;
        }
        List<FlightStatisticsDurationBucketResponse> histogram = new ArrayList<>();
        for (int index = 0; index < BUCKET_MINIMUMS.length; index++) {
            Long maximum = index + 1 < BUCKET_MINIMUMS.length ? BUCKET_MINIMUMS[index + 1] : null;
            histogram.add(new FlightStatisticsDurationBucketResponse(BUCKET_LABELS[index],
                    BUCKET_MINIMUMS[index], maximum, counts[index]));
        }
        return histogram;
    }

    private static int bucketIndex(int durationSeconds) {
        int index = 0;
        while (index + 1 < BUCKET_MINIMUMS.length && durationSeconds >= BUCKET_MINIMUMS[index + 1]) {
            index++;
        }
        return index;
    }
}
