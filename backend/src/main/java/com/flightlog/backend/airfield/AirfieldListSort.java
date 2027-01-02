package com.flightlog.backend.airfield;

import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.flight.FlightRepository;
import com.flightlog.backend.preference.UserPreferenceService;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
class AirfieldListSort {
    private static final String SORT_ERROR = "Airfield sort must be name, latitude, longitude, "
            + "elevationMeters, visibility, madbId, flightCount, or lastFlightDate";
    private static final String ORDER_ERROR = "Sort order must be asc or desc";
    private static final String ORDER_WITHOUT_SORT_ERROR = "Sort order requires a sort key";
    private static final Metrics EMPTY = new Metrics(0, null);

    private final FlightRepository flightRepository;
    private final UserPreferenceService preferenceService;

    AirfieldListSort(FlightRepository flightRepository, UserPreferenceService preferenceService) {
        this.flightRepository = flightRepository;
        this.preferenceService = preferenceService;
    }

    enum Key {
        NAME, LATITUDE, LONGITUDE, ELEVATION_METERS, VISIBILITY, MADB_ID, FLIGHT_COUNT, LAST_FLIGHT_DATE
    }

    record Request(Key key, boolean ascending) {
        boolean active() {
            return key != null;
        }
    }

    record Metrics(long flightCount, LocalDate lastFlightDate) {
    }

    static boolean hasSortKey(String sort, String order) {
        return parse(sort, order).active();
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

    static List<Airfield> sort(List<Airfield> airfields, Map<Long, Metrics> metrics, Request request) {
        if (!request.active()) {
            return airfields;
        }
        List<Airfield> sorted = new ArrayList<>(airfields);
        sorted.sort(comparator(metrics, request));
        return sorted;
    }

    static LocalDate lastFlightDate(Object value, ZoneId zone) {
        return value instanceof Instant instant ? LocalDate.ofInstant(instant, zone) : null;
    }

    Map<Long, Metrics> metricsByIds(List<Long> airfieldIds) {
        Map<Long, Metrics> metrics = new HashMap<>();
        if (airfieldIds.isEmpty()) {
            return metrics;
        }
        ZoneId zone = preferenceService.currentZone();
        for (Object[] row : flightRepository.summarizeFlightsByAirfieldIds(airfieldIds)) {
            metrics.put(((Number) row[0]).longValue(), metrics(row[1], row[2], zone));
        }
        return metrics;
    }

    Metrics metricsById(Long airfieldId) {
        var rows = flightRepository.summarizeFlightsByAirfieldId(airfieldId);
        if (rows.isEmpty()) {
            return EMPTY;
        }
        var row = rows.get(0);
        return metrics(row[0], row[1], preferenceService.currentZone());
    }

    static Metrics metrics(Object flightCount, Object lastTakeoffAt, ZoneId zone) {
        return new Metrics(flightCount instanceof Number number ? number.longValue() : 0L,
                lastFlightDate(lastTakeoffAt, zone));
    }

    static Metrics emptyMetrics() {
        return EMPTY;
    }

    private static Comparator<Airfield> comparator(Map<Long, Metrics> metrics, Request request) {
        return (left, right) -> {
            int result = compareKey(left, right, metrics, request);
            return result == 0 ? Long.compare(left.getId(), right.getId()) : result;
        };
    }

    private static int compareKey(Airfield left, Airfield right, Map<Long, Metrics> metrics, Request request) {
        if (request.key() == Key.FLIGHT_COUNT) {
            return compareNullable(metric(metrics, left).flightCount(), metric(metrics, right).flightCount(),
                    request.ascending(), Long::compare);
        }
        if (request.key() == Key.LAST_FLIGHT_DATE) {
            return compareNullable(metric(metrics, left).lastFlightDate(),
                    metric(metrics, right).lastFlightDate(), request.ascending(), LocalDate::compareTo);
        }
        return compareStored(left, right, request);
    }

    private static int compareStored(Airfield left, Airfield right, Request request) {
        boolean ascending = request.ascending();
        return switch (request.key()) {
            case NAME -> compareNullable(left.getName(), right.getName(), ascending, String.CASE_INSENSITIVE_ORDER);
            case LATITUDE -> compareNullable(left.getLatitude(), right.getLatitude(), ascending, Double::compare);
            case LONGITUDE -> compareNullable(left.getLongitude(), right.getLongitude(), ascending, Double::compare);
            case ELEVATION_METERS -> compareNullable(left.getElevationMeters(), right.getElevationMeters(),
                    ascending, Double::compare);
            case VISIBILITY -> compareNullable(left.getVisibility().name(), right.getVisibility().name(),
                    ascending, String::compareTo);
            default -> compareNullable(left.getMadbId(), right.getMadbId(), ascending,
                    String.CASE_INSENSITIVE_ORDER);
        };
    }

    private static Metrics metric(Map<Long, Metrics> metrics, Airfield airfield) {
        return metrics.getOrDefault(airfield.getId(), EMPTY);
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
        Key stored = storedKey(value);
        return stored == null ? metricKey(value) : stored;
    }

    private static Key storedKey(String value) {
        return switch (value) {
            case "name" -> Key.NAME;
            case "latitude" -> Key.LATITUDE;
            case "longitude" -> Key.LONGITUDE;
            case "elevationMeters" -> Key.ELEVATION_METERS;
            case "visibility" -> Key.VISIBILITY;
            case "madbId" -> Key.MADB_ID;
            default -> null;
        };
    }

    private static Key metricKey(String value) {
        return switch (value) {
            case "flightCount" -> Key.FLIGHT_COUNT;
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
