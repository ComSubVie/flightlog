package com.flightlog.backend.flight;

import com.flightlog.backend.battery.Battery;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Schema(requiredProperties = {"totalBatteryPacks", "averageBatteryPacksPerFlight", "batteries"})
public record FlightStatisticsBatteryUsageResponse(
        @Schema(format = "int64", minimum = "0",
                description = "Sum of the number of distinct batteries on every matching flight; 0 when no flight "
                        + "matches.")
        Long totalBatteryPacks,
        @Schema(minimum = "0",
                description = "Mean number of distinct batteries per matching flight, rounded half up to two "
                        + "decimal places; 0 when no flights match.")
        BigDecimal averageBatteryPacksPerFlight,
        @Schema(description = "One entry per battery used by at least one matching flight, including retired "
                + "batteries, sorted by flights descending, time descending, then battery ID ascending; empty when "
                + "no flight matches or no matching flight uses a battery.")
        List<FlightStatisticsBatteryResponse> batteries) {
    private static final int FLIGHTS_INDEX = 0;
    private static final int DURATION_INDEX = 1;
    private static final int AVERAGE_SCALE = 2;

    public static FlightStatisticsBatteryUsageResponse from(List<Flight> flights) {
        Map<Long, long[]> totals = new TreeMap<>();
        Map<Long, String> names = new TreeMap<>();
        long totalPacks = 0;
        for (Flight flight : flights) {
            for (Battery battery : flight.getBatteries()) {
                totalPacks++;
                names.putIfAbsent(battery.getId(), battery.getName());
                long[] values = totals.computeIfAbsent(battery.getId(), key -> new long[2]);
                values[FLIGHTS_INDEX]++;
                values[DURATION_INDEX] += flight.getDurationSeconds();
            }
        }
        List<FlightStatisticsBatteryResponse> batteries = new ArrayList<>();
        for (Map.Entry<Long, long[]> entry : totals.entrySet()) {
            long[] values = entry.getValue();
            batteries.add(new FlightStatisticsBatteryResponse(entry.getKey(), names.get(entry.getKey()),
                    values[FLIGHTS_INDEX], values[DURATION_INDEX]));
        }
        batteries.sort(Comparator.comparing(FlightStatisticsBatteryResponse::flights, Comparator.reverseOrder())
                .thenComparing(FlightStatisticsBatteryResponse::totalDurationSeconds,
                        Comparator.reverseOrder())
                .thenComparing(FlightStatisticsBatteryResponse::batteryId));
        return new FlightStatisticsBatteryUsageResponse(totalPacks, average(totalPacks, flights.size()),
                batteries);
    }

    private static BigDecimal average(long totalPacks, long flightCount) {
        if (flightCount == 0) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(totalPacks).divide(BigDecimal.valueOf(flightCount), AVERAGE_SCALE,
                RoundingMode.HALF_UP);
    }
}
