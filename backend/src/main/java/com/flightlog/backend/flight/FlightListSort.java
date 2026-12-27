package com.flightlog.backend.flight;

import com.flightlog.backend.common.web.ApiException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class FlightListSort {
    private static final String SORT_ERROR = "Flight sort must be pilotName, modelName, takeoffAt, "
            + "durationSeconds, or takeoffLandingCount";
    private static final String ORDER_ERROR = "Sort order must be asc or desc";
    private static final String ORDER_WITHOUT_SORT_ERROR = "Sort order requires a sort key";

    private FlightListSort() {
    }

    enum Key {
        PILOT_NAME, MODEL_NAME, TAKEOFF_AT, DURATION_SECONDS, TAKEOFF_LANDING_COUNT
    }

    record Request(Key key, boolean ascending) {
        boolean active() {
            return key != null;
        }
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

    static List<Flight> sort(List<Flight> flights, Request request) {
        if (!request.active()) {
            return flights;
        }
        List<Flight> sorted = new ArrayList<>(flights);
        sorted.sort(comparator(request));
        return sorted;
    }

    private static Comparator<Flight> comparator(Request request) {
        return (left, right) -> {
            int result = compareKey(left, right, request);
            return result == 0 ? Long.compare(left.getId(), right.getId()) : result;
        };
    }

    private static int compareKey(Flight left, Flight right, Request request) {
        boolean ascending = request.ascending();
        return switch (request.key()) {
            case PILOT_NAME -> compareNullable(left.getPilot().getName(), right.getPilot().getName(), ascending,
                    String.CASE_INSENSITIVE_ORDER);
            case MODEL_NAME -> compareNullable(left.getModel().getName(), right.getModel().getName(), ascending,
                    String.CASE_INSENSITIVE_ORDER);
            case TAKEOFF_AT -> compareNullable(left.getTakeoffAt(), right.getTakeoffAt(), ascending,
                    Instant::compareTo);
            case DURATION_SECONDS -> compareNullable(left.getDurationSeconds(), right.getDurationSeconds(),
                    ascending, Integer::compare);
            case TAKEOFF_LANDING_COUNT -> compareNullable(left.getTakeoffLandingCount(),
                    right.getTakeoffLandingCount(), ascending, Integer::compare);
        };
    }

    private static <T> int compareNullable(T left, T right, boolean ascending, Comparator<? super T> comparator) {
        if (left == null && right == null) {
            return 0;
        }
        if (left == null) {
            return 1;
        }
        if (right == null) {
            return -1;
        }
        int result = comparator.compare(left, right);
        if (result == 0) {
            return 0;
        }
        return ascending ? result : -result;
    }

    private static Key key(String value) {
        return switch (value) {
            case "pilotName" -> Key.PILOT_NAME;
            case "modelName" -> Key.MODEL_NAME;
            case "takeoffAt" -> Key.TAKEOFF_AT;
            case "durationSeconds" -> Key.DURATION_SECONDS;
            case "takeoffLandingCount" -> Key.TAKEOFF_LANDING_COUNT;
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
