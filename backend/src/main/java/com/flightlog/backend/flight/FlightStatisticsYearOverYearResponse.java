package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

@Schema(requiredProperties = {"years"})
public record FlightStatisticsYearOverYearResponse(
        @Schema(description = "One entry per calendar year in the caller's preferred timezone from the earliest to "
                + "the latest matching takeoff year, including years with 0 flights; empty when no flight matches.")
        List<FlightStatisticsYearResponse> years) {
    private static final int MONTHS = 12;
    private static final int FLIGHTS_INDEX = 0;
    private static final int DURATION_INDEX = 1;

    public static FlightStatisticsYearOverYearResponse from(List<Flight> flights, ZoneId zone) {
        TreeMap<Integer, long[][]> totals = new TreeMap<>();
        for (Flight flight : flights) {
            LocalDate date = FlightStatisticsTimelineResponse.localDate(flight, zone);
            int year = date.getYear();
            int month = date.getMonthValue() - 1;
            long[][] months = totals.computeIfAbsent(year, key -> new long[MONTHS][2]);
            months[month][FLIGHTS_INDEX]++;
            months[month][DURATION_INDEX] += flight.getDurationSeconds();
        }
        List<FlightStatisticsYearResponse> years = new ArrayList<>();
        if (totals.isEmpty()) {
            return new FlightStatisticsYearOverYearResponse(years);
        }
        for (int year = totals.firstKey(); year <= totals.lastKey(); year++) {
            years.add(year(year, totals.getOrDefault(year, new long[MONTHS][2])));
        }
        return new FlightStatisticsYearOverYearResponse(years);
    }

    private static FlightStatisticsYearResponse year(int year, long[][] months) {
        long flights = 0;
        long duration = 0;
        List<FlightStatisticsMonthResponse> monthResponses = new ArrayList<>();
        for (int index = 0; index < MONTHS; index++) {
            flights += months[index][FLIGHTS_INDEX];
            duration += months[index][DURATION_INDEX];
            monthResponses.add(new FlightStatisticsMonthResponse(year, index + 1, months[index][FLIGHTS_INDEX],
                    months[index][DURATION_INDEX]));
        }
        return new FlightStatisticsYearResponse(year, flights, duration, monthResponses);
    }
}
