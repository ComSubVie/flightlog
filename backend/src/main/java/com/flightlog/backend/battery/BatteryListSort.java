package com.flightlog.backend.battery;

import com.flightlog.backend.common.web.ApiException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class BatteryListSort {
    private static final String SORT_ERROR = "Battery sort must be name, cellCount, capacity, cycles, "
            + "healthScore, or status";
    private static final String ORDER_ERROR = "Sort order must be asc or desc";
    private static final String ORDER_WITHOUT_SORT_ERROR = "Sort order requires a sort key";

    private BatteryListSort() {
    }

    enum Key {
        NAME, CELL_COUNT, CAPACITY, CYCLES, HEALTH_SCORE, STATUS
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

    static List<Battery> sort(List<Battery> batteries, Request request) {
        if (!request.active()) {
            return batteries;
        }
        List<Battery> sorted = new ArrayList<>(batteries);
        sorted.sort(comparator(request));
        return sorted;
    }

    private static Comparator<Battery> comparator(Request request) {
        return (left, right) -> {
            int result = compareKey(left, right, request);
            return result == 0 ? Long.compare(left.getId(), right.getId()) : result;
        };
    }

    private static int compareKey(Battery left, Battery right, Request request) {
        boolean ascending = request.ascending();
        return switch (request.key()) {
            case NAME -> compareNullable(left.getName(), right.getName(), ascending, String.CASE_INSENSITIVE_ORDER);
            case CELL_COUNT -> compareNullable(left.getCellCount(), right.getCellCount(), ascending,
                    Integer::compare);
            case CAPACITY -> compareNullable(left.getCapacity(), right.getCapacity(), ascending,
                    BigDecimal::compareTo);
            case CYCLES -> compareNullable(left.getCycles(), right.getCycles(), ascending, Integer::compare);
            case HEALTH_SCORE -> compareNullable(left.getHealthScore(), right.getHealthScore(), ascending,
                    Integer::compare);
            case STATUS -> compareNullable(left.getStatus().name(), right.getStatus().name(), ascending,
                    String::compareTo);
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
            case "name" -> Key.NAME;
            case "cellCount" -> Key.CELL_COUNT;
            case "capacity" -> Key.CAPACITY;
            case "cycles" -> Key.CYCLES;
            case "healthScore" -> Key.HEALTH_SCORE;
            case "status" -> Key.STATUS;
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
