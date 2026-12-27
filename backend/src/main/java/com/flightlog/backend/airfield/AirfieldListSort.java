package com.flightlog.backend.airfield;

import com.flightlog.backend.common.web.ApiException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class AirfieldListSort {
    private static final String SORT_ERROR = "Airfield sort must be name, latitude, longitude, "
            + "elevationMeters, visibility, or madbId";
    private static final String ORDER_ERROR = "Sort order must be asc or desc";
    private static final String ORDER_WITHOUT_SORT_ERROR = "Sort order requires a sort key";

    private AirfieldListSort() {
    }

    enum Key {
        NAME, LATITUDE, LONGITUDE, ELEVATION_METERS, VISIBILITY, MADB_ID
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

    static List<Airfield> sort(List<Airfield> airfields, Request request) {
        if (!request.active()) {
            return airfields;
        }
        List<Airfield> sorted = new ArrayList<>(airfields);
        sorted.sort(comparator(request));
        return sorted;
    }

    private static Comparator<Airfield> comparator(Request request) {
        return (left, right) -> {
            int result = compareKey(left, right, request);
            return result == 0 ? Long.compare(left.getId(), right.getId()) : result;
        };
    }

    private static int compareKey(Airfield left, Airfield right, Request request) {
        boolean ascending = request.ascending();
        return switch (request.key()) {
            case NAME -> compareNullable(left.getName(), right.getName(), ascending, String.CASE_INSENSITIVE_ORDER);
            case LATITUDE -> compareNullable(left.getLatitude(), right.getLatitude(), ascending, Double::compare);
            case LONGITUDE -> compareNullable(left.getLongitude(), right.getLongitude(), ascending, Double::compare);
            case ELEVATION_METERS -> compareNullable(left.getElevationMeters(), right.getElevationMeters(),
                    ascending, Double::compare);
            case VISIBILITY -> compareNullable(left.getVisibility().name(), right.getVisibility().name(),
                    ascending, String::compareTo);
            case MADB_ID -> compareNullable(left.getMadbId(), right.getMadbId(), ascending,
                    String.CASE_INSENSITIVE_ORDER);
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
            case "latitude" -> Key.LATITUDE;
            case "longitude" -> Key.LONGITUDE;
            case "elevationMeters" -> Key.ELEVATION_METERS;
            case "visibility" -> Key.VISIBILITY;
            case "madbId" -> Key.MADB_ID;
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
