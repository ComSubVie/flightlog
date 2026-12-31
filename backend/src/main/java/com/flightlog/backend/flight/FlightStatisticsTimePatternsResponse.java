package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

@Schema(requiredProperties = {"weekdays", "hours", "months"})
public record FlightStatisticsTimePatternsResponse(
        @Schema(description = "Seven entries in Monday-to-Sunday order with key values MONDAY through SUNDAY; "
                + "every entry is present with 0 values when no flight matches.")
        List<FlightStatisticsPeriodResponse> weekdays,
        @Schema(description = "Twenty-four entries in order with decimal string key values \"0\" through \"23\" for "
                + "the takeoff hour in the caller's preferred timezone; every entry is present with 0 values when "
                + "no flight matches.")
        List<FlightStatisticsPeriodResponse> hours,
        @Schema(description = "Twelve entries in order with decimal string key values \"1\" through \"12\" for the "
                + "takeoff month in the caller's preferred timezone; every entry is present with 0 values when no "
                + "flight matches.")
        List<FlightStatisticsPeriodResponse> months) {
    private static final DayOfWeek[] WEEKDAYS = {DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY};
    private static final int HOURS = 24;
    private static final int MONTHS = 12;
    private static final int FLIGHT_INDEX = 0;
    private static final int DURATION_INDEX = 1;

    public static FlightStatisticsTimePatternsResponse from(List<Flight> flights, ZoneId zone) {
        long[][] weekdayTotals = new long[WEEKDAYS.length][2];
        long[][] hourTotals = new long[HOURS][2];
        long[][] monthTotals = new long[MONTHS][2];
        for (Flight flight : flights) {
            LocalDate date = FlightStatisticsTimelineResponse.localDate(flight, zone);
            accumulate(weekdayTotals, weekdayIndex(date.getDayOfWeek()), flight.getDurationSeconds());
            accumulate(hourTotals, LocalTime.ofInstant(flight.getTakeoffAt(), zone).getHour(),
                    flight.getDurationSeconds());
            accumulate(monthTotals, date.getMonthValue() - 1, flight.getDurationSeconds());
        }
        return new FlightStatisticsTimePatternsResponse(weekdays(weekdayTotals), hours(hourTotals),
                months(monthTotals));
    }

    private static void accumulate(long[][] totals, int index, int durationSeconds) {
        totals[index][FLIGHT_INDEX]++;
        totals[index][DURATION_INDEX] += durationSeconds;
    }

    private static int weekdayIndex(DayOfWeek dayOfWeek) {
        for (int index = 0; index < WEEKDAYS.length; index++) {
            if (WEEKDAYS[index] == dayOfWeek) {
                return index;
            }
        }
        return 0;
    }

    private static List<FlightStatisticsPeriodResponse> weekdays(long[][] totals) {
        List<FlightStatisticsPeriodResponse> weekdays = new ArrayList<>();
        for (int index = 0; index < WEEKDAYS.length; index++) {
            weekdays.add(period(WEEKDAYS[index].name(), totals[index]));
        }
        return weekdays;
    }

    private static List<FlightStatisticsPeriodResponse> hours(long[][] totals) {
        List<FlightStatisticsPeriodResponse> hours = new ArrayList<>();
        for (int index = 0; index < HOURS; index++) {
            hours.add(period(String.valueOf(index), totals[index]));
        }
        return hours;
    }

    private static List<FlightStatisticsPeriodResponse> months(long[][] totals) {
        List<FlightStatisticsPeriodResponse> months = new ArrayList<>();
        for (int index = 0; index < MONTHS; index++) {
            months.add(period(String.valueOf(index + 1), totals[index]));
        }
        return months;
    }

    private static FlightStatisticsPeriodResponse period(String key, long[] totals) {
        return new FlightStatisticsPeriodResponse(key, totals[FLIGHT_INDEX], totals[DURATION_INDEX]);
    }
}
