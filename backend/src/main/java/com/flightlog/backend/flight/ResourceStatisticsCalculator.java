package com.flightlog.backend.flight;

import com.flightlog.backend.security.AccessPolicy;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class ResourceStatisticsCalculator {
    private ResourceStatisticsCalculator() {
    }

    public static Set<Long> hiddenAirfieldIds(List<Flight> flights, AccessPolicy accessPolicy) {
        Set<Long> hidden = new HashSet<>();
        for (Flight flight : flights) {
            if (!accessPolicy.canReadAirfield(flight.getAirfield())) {
                hidden.add(flight.getAirfield().getId());
            }
        }
        return hidden;
    }

    public static FlightStatisticsTimelineResponse timeline(List<Flight> flights, ZoneId zone) {
        return FlightStatisticsTimelineResponse.from(flights, zone);
    }

    public static List<FlightStatisticsAirfieldRankingResponse> airfieldRanking(List<Flight> flights,
            Set<Long> hiddenAirfieldIds) {
        return FlightStatisticsRankingsResponse.from(flights, hiddenAirfieldIds).airfields();
    }

    public static FlightStatisticsRankingResponse mostUsedModel(List<Flight> flights,
            Set<Long> hiddenAirfieldIds) {
        List<FlightStatisticsRankingResponse> models =
                FlightStatisticsRankingsResponse.from(flights, hiddenAirfieldIds).models();
        return models.isEmpty() ? null : models.get(0);
    }

    public static int longestStreakDays(List<FlightStatisticsDayResponse> daily) {
        int longest = 0;
        int current = 0;
        for (FlightStatisticsDayResponse day : daily) {
            if (hasFlights(day)) {
                current++;
                longest = Math.max(longest, current);
            } else {
                current = 0;
            }
        }
        return longest;
    }

    public static int latestStreakDays(List<FlightStatisticsDayResponse> daily) {
        int current = 0;
        for (int index = daily.size() - 1; index >= 0; index--) {
            if (!hasFlights(daily.get(index))) {
                break;
            }
            current++;
        }
        return current;
    }

    public static FlightStatisticsDayResponse busiestDay(List<FlightStatisticsDayResponse> daily) {
        FlightStatisticsDayResponse best = null;
        for (FlightStatisticsDayResponse day : daily) {
            if (hasFlights(day) && (best == null || flights(day) > flights(best))) {
                best = day;
            }
        }
        return best;
    }

    public static LocalDate firstFlightDate(List<FlightStatisticsDayResponse> daily) {
        return daily.isEmpty() ? null : daily.get(0).date();
    }

    public static LocalDate lastFlightDate(List<FlightStatisticsDayResponse> daily) {
        return daily.isEmpty() ? null : daily.get(daily.size() - 1).date();
    }

    public static int currentYear(ZoneId zone) {
        return LocalDate.now(zone).getYear();
    }

    public static long countInYear(List<FlightStatisticsDayResponse> daily, int year) {
        long total = 0;
        for (FlightStatisticsDayResponse day : daily) {
            if (day.date().getYear() == year) {
                total += flights(day);
            }
        }
        return total;
    }

    public static long totalFlights(List<FlightStatisticsDayResponse> daily) {
        long total = 0;
        for (FlightStatisticsDayResponse day : daily) {
            total += flights(day);
        }
        return total;
    }

    public static long flightsSince(List<FlightStatisticsDayResponse> daily, LocalDate date) {
        if (date == null) {
            return totalFlights(daily);
        }
        long total = 0;
        for (FlightStatisticsDayResponse day : daily) {
            if (day.date().isAfter(date)) {
                total += flights(day);
            }
        }
        return total;
    }

    public static long averageSeconds(long totalDurationSeconds, long flightCount) {
        if (flightCount <= 0) {
            return 0;
        }
        return BigDecimal.valueOf(totalDurationSeconds)
                .divide(BigDecimal.valueOf(flightCount), 0, RoundingMode.HALF_UP)
                .longValue();
    }

    public static BigDecimal average(long numerator, long denominator, int scale) {
        if (denominator <= 0) {
            return BigDecimal.ZERO.setScale(scale);
        }
        return BigDecimal.valueOf(numerator)
                .divide(BigDecimal.valueOf(denominator), scale, RoundingMode.HALF_UP);
    }

    public static long distinctModels(List<Flight> flights) {
        return flights.stream().map(flight -> flight.getModel().getId()).distinct().count();
    }

    public static long totalBatteries(List<Flight> flights) {
        long total = 0;
        for (Flight flight : flights) {
            total += flight.getBatteries().size();
        }
        return total;
    }

    public static long totalTakeoffs(List<Flight> flights) {
        long total = 0;
        for (Flight flight : flights) {
            Integer count = flight.getTakeoffLandingCount();
            total += count == null ? 1 : count;
        }
        return total;
    }

    private static boolean hasFlights(FlightStatisticsDayResponse day) {
        return flights(day) > 0;
    }

    private static long flights(FlightStatisticsDayResponse day) {
        return day.flights() == null ? 0 : day.flights();
    }
}
