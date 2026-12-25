package com.flightlog.backend.model;

import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.flight.ResourceStatisticsCalculator;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.security.access.AccessDeniedException;

final class ModelListSort {
    private static final String SORT_ERROR = "Model sort must be flightCount, totalDurationSeconds, "
            + "averageDurationSeconds, or usagePerPilot";
    private static final String ORDER_ERROR = "Sort order must be asc or desc";
    private static final String ORDER_WITHOUT_SORT_ERROR = "Sort order requires a sort key";
    private static final Metrics EMPTY = new Metrics(0, 0);

    private ModelListSort() {
    }

    enum Key {
        FLIGHT_COUNT, TOTAL_DURATION_SECONDS, AVERAGE_DURATION_SECONDS, USAGE_PER_PILOT
    }

    record Request(Key key, boolean ascending) {
        boolean active() {
            return key != null;
        }
    }

    record Metrics(long flightCount, long totalDurationSeconds) {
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

    static List<AircraftModel> sort(List<AircraftModel> models, Map<Long, Metrics> metrics, Request request) {
        if (!request.active()) {
            return models;
        }
        List<AircraftModel> sorted = new ArrayList<>(models);
        sorted.sort(comparator(metrics, request));
        return sorted;
    }

    static Map<Long, Metrics> metrics(List<Object[]> totals) {
        Map<Long, Metrics> metrics = new HashMap<>();
        if (totals == null) {
            return metrics;
        }
        for (Object[] row : totals) {
            metrics.put(((Number) row[0]).longValue(), new Metrics(((Number) row[1]).longValue(),
                    ((Number) row[2]).longValue()));
        }
        return metrics;
    }

    static RuntimeException accessDenied(String message) {
        return new AccessDeniedException(message);
    }

    private static Comparator<AircraftModel> comparator(Map<Long, Metrics> metrics, Request request) {
        return (left, right) -> {
            int result = compareKey(left, right, metrics, request);
            return result == 0 ? Long.compare(left.getId(), right.getId()) : result;
        };
    }

    private static int compareKey(AircraftModel left, AircraftModel right, Map<Long, Metrics> metrics,
            Request request) {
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
            case USAGE_PER_PILOT -> compareDecimals(
                    ResourceStatisticsCalculator.average(leftMetrics.flightCount(),
                            Math.max(1, left.getPilots().size()), 2),
                    ResourceStatisticsCalculator.average(rightMetrics.flightCount(),
                            Math.max(1, right.getPilots().size()), 2),
                    request.ascending());
        };
    }

    private static int compareNumbers(long left, long right, boolean ascending) {
        if (left == right) {
            return 0;
        }
        return ascending ? Long.compare(left, right) : Long.compare(right, left);
    }

    private static int compareDecimals(BigDecimal left, BigDecimal right, boolean ascending) {
        int result = left.compareTo(right);
        if (result == 0) {
            return 0;
        }
        return ascending ? result : -result;
    }

    private static Metrics metric(Map<Long, Metrics> metrics, AircraftModel model) {
        return metrics.getOrDefault(model.getId(), EMPTY);
    }

    private static Key key(String value) {
        return switch (value) {
            case "flightCount" -> Key.FLIGHT_COUNT;
            case "totalDurationSeconds" -> Key.TOTAL_DURATION_SECONDS;
            case "averageDurationSeconds" -> Key.AVERAGE_DURATION_SECONDS;
            case "usagePerPilot" -> Key.USAGE_PER_PILOT;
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
