package com.flightlog.backend.pilot;

import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.flight.ResourceStatisticsCalculator;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

final class PilotListSort {
    private static final String SORT_ERROR = "Pilot sort must be flightCount, totalDurationSeconds, "
            + "averageDurationSeconds, or lastFlightDate";
    private static final String ORDER_ERROR = "Sort order must be asc or desc";
    private static final String ORDER_WITHOUT_SORT_ERROR = "Sort order requires a sort key";
    private static final Metrics EMPTY = new Metrics(0, 0, null);

    private PilotListSort() {
    }

    enum Key {
        FLIGHT_COUNT, TOTAL_DURATION_SECONDS, AVERAGE_DURATION_SECONDS, LAST_FLIGHT_DATE
    }

    record Request(Key key, boolean ascending) {
        boolean active() {
            return key != null;
        }
    }

    record Metrics(long flightCount, long totalDurationSeconds, LocalDate lastFlightDate) {
    }

    static Request parse(String sort, String order) {
        String sortValue = trimmed(sort);
        String orderValue = trimmed(order);
        if (sortValue == null) {
            if (orderValue != null) {
                throw ApiException.badRequest(ORDER_WITHOUT_SORT_ERROR, "order", ORDER_WITHOUT_SORT_ERROR);
            }
            return new Request(null, false);
        }
        return new Request(key(sortValue), ascending(orderValue));
    }

    static List<Pilot> sort(List<Pilot> pilots, Map<Long, Metrics> metrics, Request request) {
        if (!request.active()) {
            return pilots;
        }
        List<Pilot> sorted = new ArrayList<>(pilots);
        sorted.sort(comparator(metrics, request));
        return sorted;
    }

    static LocalDate lastFlightDate(Object value) {
        return value instanceof Instant instant ? LocalDate.ofInstant(instant, ZoneOffset.UTC) : null;
    }

    private static Comparator<Pilot> comparator(Map<Long, Metrics> metrics, Request request) {
        return (left, right) -> {
            int result = compareKey(left, right, metrics, request);
            return result == 0 ? Long.compare(left.getId(), right.getId()) : result;
        };
    }

    private static int compareKey(Pilot left, Pilot right, Map<Long, Metrics> metrics, Request request) {
        Metrics leftMetrics = metric(metrics, left);
        Metrics rightMetrics = metric(metrics, right);
        return switch (request.key()) {
            case FLIGHT_COUNT -> compareNumbers(leftMetrics.flightCount(), rightMetrics.flightCount(),
                    request.ascending());
            case TOTAL_DURATION_SECONDS -> compareNumbers(leftMetrics.totalDurationSeconds(),
                    rightMetrics.totalDurationSeconds(), request.ascending());
            case AVERAGE_DURATION_SECONDS -> compareNumbers(
                    ResourceStatisticsCalculator.averageSeconds(leftMetrics.totalDurationSeconds(),
                            leftMetrics.flightCount()),
                    ResourceStatisticsCalculator.averageSeconds(rightMetrics.totalDurationSeconds(),
                            rightMetrics.flightCount()),
                    request.ascending());
            case LAST_FLIGHT_DATE -> compareDates(leftMetrics.lastFlightDate(), rightMetrics.lastFlightDate(),
                    request.ascending());
        };
    }

    private static int compareNumbers(long left, long right, boolean ascending) {
        if (left == right) {
            return 0;
        }
        return ascending ? Long.compare(left, right) : Long.compare(right, left);
    }

    private static int compareDates(LocalDate left, LocalDate right, boolean ascending) {
        if (left == null && right == null) {
            return 0;
        }
        if (left == null) {
            return 1;
        }
        if (right == null) {
            return -1;
        }
        if (left.equals(right)) {
            return 0;
        }
        return ascending ? left.compareTo(right) : right.compareTo(left);
    }

    private static Metrics metric(Map<Long, Metrics> metrics, Pilot pilot) {
        return metrics.getOrDefault(pilot.getId(), EMPTY);
    }

    private static Key key(String value) {
        return switch (value) {
            case "flightCount" -> Key.FLIGHT_COUNT;
            case "totalDurationSeconds" -> Key.TOTAL_DURATION_SECONDS;
            case "averageDurationSeconds" -> Key.AVERAGE_DURATION_SECONDS;
            case "lastFlightDate" -> Key.LAST_FLIGHT_DATE;
            default -> throw ApiException.badRequest(SORT_ERROR, "sort", SORT_ERROR);
        };
    }

    private static boolean ascending(String value) {
        if (value == null) {
            return false;
        }
        return switch (value) {
            case "asc" -> true;
            case "desc" -> false;
            default -> throw ApiException.badRequest(ORDER_ERROR, "order", ORDER_ERROR);
        };
    }

    private static String trimmed(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
