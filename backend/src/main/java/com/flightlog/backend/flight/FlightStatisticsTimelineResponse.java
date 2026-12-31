package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

@Schema(requiredProperties = {"daily", "monthly"})
public record FlightStatisticsTimelineResponse(
        @Schema(description = "One entry per calendar day in the caller's preferred timezone from the earliest to "
                + "the latest matching takeoff date, including days with 0 flights; empty when no flight matches.")
        List<FlightStatisticsDayResponse> daily,
        @Schema(description = "One entry per calendar month in the caller's preferred timezone from the earliest to "
                + "the latest matching takeoff month, including months with 0 flights; empty when no flight matches.")
        List<FlightStatisticsMonthResponse> monthly) {
    public static FlightStatisticsTimelineResponse from(List<Flight> flights, ZoneId zone) {
        TreeMap<LocalDate, Long> dayCounts = new TreeMap<>();
        TreeMap<YearMonth, long[]> monthTotals = new TreeMap<>();
        for (Flight flight : flights) {
            LocalDate date = localDate(flight, zone);
            dayCounts.merge(date, 1L, Long::sum);
            long[] totals = monthTotals.computeIfAbsent(YearMonth.from(date), key -> new long[2]);
            totals[0]++;
            totals[1] += flight.getDurationSeconds();
        }
        return new FlightStatisticsTimelineResponse(daily(dayCounts), monthly(monthTotals));
    }

    static LocalDate localDate(Flight flight, ZoneId zone) {
        return LocalDate.ofInstant(flight.getTakeoffAt(), zone);
    }

    private static List<FlightStatisticsDayResponse> daily(TreeMap<LocalDate, Long> dayCounts) {
        List<FlightStatisticsDayResponse> daily = new ArrayList<>();
        if (dayCounts.isEmpty()) {
            return daily;
        }
        LocalDate last = dayCounts.lastKey();
        for (LocalDate date = dayCounts.firstKey(); !date.isAfter(last); date = date.plusDays(1)) {
            daily.add(new FlightStatisticsDayResponse(date, dayCounts.getOrDefault(date, 0L)));
        }
        return daily;
    }

    private static List<FlightStatisticsMonthResponse> monthly(TreeMap<YearMonth, long[]> monthTotals) {
        List<FlightStatisticsMonthResponse> monthly = new ArrayList<>();
        if (monthTotals.isEmpty()) {
            return monthly;
        }
        YearMonth last = monthTotals.lastKey();
        for (YearMonth month = monthTotals.firstKey(); !month.isAfter(last); month = month.plusMonths(1)) {
            long[] totals = monthTotals.getOrDefault(month, new long[2]);
            monthly.add(new FlightStatisticsMonthResponse(month.getYear(), month.getMonthValue(), totals[0],
                    totals[1]));
        }
        return monthly;
    }
}
