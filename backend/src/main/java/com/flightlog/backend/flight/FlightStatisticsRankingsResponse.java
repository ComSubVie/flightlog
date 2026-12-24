package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

@Schema(requiredProperties = {"pilots", "models", "airfields"})
public record FlightStatisticsRankingsResponse(
        @Schema(description = "One entry per pilot with at least one matching flight, sorted by flights descending, "
                + "time descending, then pilot ID ascending; empty when no flight matches.")
        List<FlightStatisticsRankingResponse> pilots,
        @Schema(description = "One entry per model with at least one matching flight, sorted by flights descending, "
                + "time descending, then model ID ascending; empty when no flight matches.")
        List<FlightStatisticsRankingResponse> models,
        @Schema(description = "One entry per readable airfield with at least one matching flight plus one combined "
                + "hidden entry with null airfieldId and name when any matching flight uses an airfield the caller "
                + "cannot read; sorted by flights descending, time descending, then readable airfield ID ascending "
                + "with the hidden entry last on ties; empty when no flight matches.")
        List<FlightStatisticsAirfieldRankingResponse> airfields) {
    private static final int FLIGHTS_INDEX = 0;
    private static final int DURATION_INDEX = 1;

    public static FlightStatisticsRankingsResponse from(List<Flight> flights, Set<Long> hiddenAirfieldIds) {
        return new FlightStatisticsRankingsResponse(rankings(flights, true), rankings(flights, false),
                airfieldRankings(flights, hiddenAirfieldIds));
    }

    private static List<FlightStatisticsRankingResponse> rankings(List<Flight> flights, boolean pilot) {
        Map<Long, long[]> totals = new TreeMap<>();
        Map<Long, String> names = new TreeMap<>();
        for (Flight flight : flights) {
            Long id = pilot ? flight.getPilot().getId() : flight.getModel().getId();
            names.putIfAbsent(id, pilot ? flight.getPilot().getName() : flight.getModel().getName());
            accumulate(totals, id, flight.getDurationSeconds());
        }
        List<FlightStatisticsRankingResponse> rankings = new ArrayList<>();
        for (Map.Entry<Long, long[]> entry : totals.entrySet()) {
            long[] values = entry.getValue();
            rankings.add(new FlightStatisticsRankingResponse(entry.getKey(), names.get(entry.getKey()),
                    values[FLIGHTS_INDEX], values[DURATION_INDEX]));
        }
        rankings.sort(Comparator.comparing(FlightStatisticsRankingResponse::flights, Comparator.reverseOrder())
                .thenComparing(FlightStatisticsRankingResponse::totalDurationSeconds, Comparator.reverseOrder())
                .thenComparing(FlightStatisticsRankingResponse::id));
        return rankings;
    }

    private static List<FlightStatisticsAirfieldRankingResponse> airfieldRankings(List<Flight> flights,
            Set<Long> hiddenAirfieldIds) {
        Map<Long, long[]> totals = new TreeMap<>();
        Map<Long, String> names = new TreeMap<>();
        long[] hiddenTotals = new long[2];
        boolean hidden = false;
        for (Flight flight : flights) {
            Long airfieldId = flight.getAirfield().getId();
            if (hiddenAirfieldIds.contains(airfieldId)) {
                hidden = true;
                accumulateHidden(hiddenTotals, flight.getDurationSeconds());
            } else {
                names.putIfAbsent(airfieldId, flight.getAirfield().getName());
                accumulate(totals, airfieldId, flight.getDurationSeconds());
            }
        }
        List<FlightStatisticsAirfieldRankingResponse> rankings = new ArrayList<>();
        for (Map.Entry<Long, long[]> entry : totals.entrySet()) {
            long[] values = entry.getValue();
            rankings.add(new FlightStatisticsAirfieldRankingResponse(entry.getKey(), names.get(entry.getKey()),
                    values[FLIGHTS_INDEX], values[DURATION_INDEX]));
        }
        if (hidden) {
            rankings.add(new FlightStatisticsAirfieldRankingResponse(null, null, hiddenTotals[FLIGHTS_INDEX],
                    hiddenTotals[DURATION_INDEX]));
        }
        rankings.sort(Comparator.comparing(FlightStatisticsAirfieldRankingResponse::flights,
                        Comparator.reverseOrder())
                .thenComparing(FlightStatisticsAirfieldRankingResponse::totalDurationSeconds,
                        Comparator.reverseOrder())
                .thenComparing(entry -> entry.airfieldId() == null)
                .thenComparing(FlightStatisticsAirfieldRankingResponse::airfieldId,
                        Comparator.nullsLast(Comparator.naturalOrder())));
        return rankings;
    }

    private static void accumulate(Map<Long, long[]> totals, Long id, int durationSeconds) {
        long[] values = totals.computeIfAbsent(id, key -> new long[2]);
        values[FLIGHTS_INDEX]++;
        values[DURATION_INDEX] += durationSeconds;
    }

    private static void accumulateHidden(long[] totals, int durationSeconds) {
        totals[FLIGHTS_INDEX]++;
        totals[DURATION_INDEX] += durationSeconds;
    }
}
