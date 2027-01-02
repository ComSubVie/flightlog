package com.flightlog.backend.weather;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class GeosphereWeatherClient {
    private static final Logger LOGGER = LoggerFactory.getLogger(GeosphereWeatherClient.class);
    private static final String STATION_FILTER_PATH =
            "/station/historical/klima-v2-10min/filter?is_active=true";
    private static final String OBSERVATION_PATH = "/station/historical/klima-v2-10min";
    private static final String OBSERVATION_PARAMETERS = "parameters=tl,ff,dd,ffx,p,rf,so";
    private static final int MINUTE_TEXT_LENGTH = 16;
    private static final String PARAMETER_TEMPERATURE = "tl";
    private static final String PARAMETER_WIND_SPEED = "ff";
    private static final String PARAMETER_WIND_DIRECTION = "dd";
    private static final String PARAMETER_WIND_GUST = "ffx";
    private static final String PARAMETER_AIR_PRESSURE = "p";
    private static final String PARAMETER_HUMIDITY = "rf";
    private static final String PARAMETER_SUN_DURATION = "so";
    private static final String ACCEPT_HEADER = "application/json";
    private static final long TEN_MINUTE_SECONDS = 600L;
    private static final long OBSERVATION_LOOKBACK_SECONDS = 6L * 3600L;
    private static final double EARTH_RADIUS_KM = 6371.0;
    private static final double MAX_STATION_DISTANCE_KM = 50.0;
    private static final double DISTANCE_EPSILON_KM = 1e-9;
    private static final BigDecimal WIND_SPEED_FACTOR = new BigDecimal("3.6");
    private static final BigDecimal AIR_PRESSURE_MIN = BigDecimal.ZERO;
    private static final BigDecimal AIR_PRESSURE_MAX = new BigDecimal("1500");
    private static final BigDecimal HUMIDITY_MIN = BigDecimal.ZERO;
    private static final BigDecimal HUMIDITY_MAX = new BigDecimal("100");
    private static final BigDecimal SUN_DURATION_MIN = BigDecimal.ZERO;
    private static final BigDecimal SUN_DURATION_MAX = new BigDecimal("600");
    private static final int FULL_CIRCLE_DEGREES = 360;
    private static final int DECIMAL_SCALE = 1;
    private static final int HTTP_OK = 200;
    private static final int HTTP_RATE_LIMITED = 429;
    private static final Duration STATION_CACHE_DURATION = Duration.ofHours(1);

    private final String baseUrl;
    private final long timeoutMillis;
    private final Clock clock;
    private final long backfillRequestIntervalMillis;
    private final Runnable sleeper;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private JsonNode cachedStations;
    private Instant stationCacheExpiry;
    private Long lastBackfillRequestMillis;

    @Autowired
    public GeosphereWeatherClient(
            @Value("${flightlog.weather.geosphere.base-url:https://dataset.api.hub.geosphere.at/v1}")
            String baseUrl,
            @Value("${flightlog.weather.geosphere.timeout-millis:5000}") long timeoutMillis,
            @Value("${flightlog.weather.geosphere.backfill-request-interval-millis:200}")
            long backfillRequestIntervalMillis) {
        this(baseUrl, timeoutMillis, Clock.systemUTC(), backfillRequestIntervalMillis, null);
    }

    public GeosphereWeatherClient(String baseUrl, long timeoutMillis, Clock clock) {
        this(baseUrl, timeoutMillis, clock, 0L, null);
    }

    public GeosphereWeatherClient(String baseUrl, long timeoutMillis, Clock clock,
            long backfillRequestIntervalMillis, Runnable sleeper) {
        String trimmed = baseUrl.trim();
        this.baseUrl = trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
        this.timeoutMillis = timeoutMillis;
        this.clock = clock;
        this.backfillRequestIntervalMillis = backfillRequestIntervalMillis;
        this.sleeper = sleeper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(timeoutMillis))
                .build();
    }

    public WeatherSuggestionResponse suggest(double latitude, double longitude, Instant takeoffAt) {
        return lookup(latitude, longitude, takeoffAt, false).suggestion();
    }

    public WeatherLookupResult suggestForBackfill(double latitude, double longitude, Instant takeoffAt) {
        return lookup(latitude, longitude, takeoffAt, true);
    }

    public WeatherSuggestionResponse current(double latitude, double longitude, Instant now) {
        boolean[] rateLimited = new boolean[1];
        JsonNode stations = activeStations(false, rateLimited);
        if (rateLimited[0]) {
            return WeatherSuggestionResponse.unavailable();
        }
        JsonNode station = nearestStation(stations, latitude, longitude);
        if (station == null) {
            LOGGER.info("No active GeoSphere klima-v2-10min station within {} km of {}, {}",
                    MAX_STATION_DISTANCE_KM, latitude, longitude);
            return WeatherSuggestionResponse.unavailable();
        }
        String url = currentObservationUrl(station.path("id").asText(), now);
        JsonNode fetched = getJson(url, false, rateLimited);
        if (rateLimited[0]) {
            return WeatherSuggestionResponse.unavailable();
        }
        return currentResponse(fetched, station.path("name").asText(), now);
    }

    private WeatherLookupResult lookup(double latitude, double longitude, Instant takeoffAt, boolean backfill) {
        boolean[] rateLimited = new boolean[1];
        JsonNode stations = activeStations(backfill, rateLimited);
        if (rateLimited[0]) {
            return WeatherLookupResult.rateLimitedLookup();
        }
        JsonNode station = nearestStation(stations, latitude, longitude);
        if (station == null) {
            LOGGER.info("No active GeoSphere klima-v2-10min station within {} km of {}, {}",
                    MAX_STATION_DISTANCE_KM, latitude, longitude);
            return WeatherLookupResult.unavailable();
        }
        Instant boundary = truncateToTenMinutes(takeoffAt);
        String url = observationUrl(station.path("id").asText(), boundary);
        JsonNode fetched = getJson(url, backfill, rateLimited);
        if (rateLimited[0]) {
            return WeatherLookupResult.rateLimitedLookup();
        }
        WeatherSuggestionResponse response = observationResponse(fetched,
                station.path("name").asText(), boundary);
        return new WeatherLookupResult(response, false);
    }

    private synchronized JsonNode activeStations(boolean backfill, boolean[] rateLimited) {
        Instant now = clock.instant();
        if (cachedStations != null && now.isBefore(stationCacheExpiry)) {
            return cachedStations;
        }
        JsonNode root = getJson(baseUrl + STATION_FILTER_PATH, backfill, rateLimited);
        if (rateLimited[0]) {
            return null;
        }
        JsonNode loaded = loadStations(root);
        if (loaded == null) {
            LOGGER.warn("GeoSphere klima-v2-10min station filter response is invalid");
            return null;
        }
        cachedStations = loaded;
        stationCacheExpiry = now.plus(STATION_CACHE_DURATION);
        return loaded;
    }

    private static JsonNode loadStations(JsonNode root) {
        if (root == null) {
            return null;
        }
        JsonNode stations = root.path("matching_stations");
        if (!stations.isArray()) {
            return null;
        }
        for (JsonNode station : stations) {
            if (!isValidStation(station)) {
                return null;
            }
        }
        return stations;
    }

    private static boolean isValidStation(JsonNode station) {
        return station.isObject() && hasValidIdentity(station) && hasValidCoordinates(station);
    }

    private static boolean hasValidIdentity(JsonNode station) {
        JsonNode id = station.path("id");
        return id.isTextual() && !id.asText().isBlank() && station.path("name").isTextual();
    }

    private static boolean hasValidCoordinates(JsonNode station) {
        return station.path("lat").isNumber() && station.path("lon").isNumber();
    }

    private static JsonNode nearestStation(JsonNode stations, double latitude, double longitude) {
        if (stations == null) {
            return null;
        }
        JsonNode nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (JsonNode station : stations) {
            double distance = distanceKm(latitude, longitude,
                    station.path("lat").asDouble(), station.path("lon").asDouble());
            if (distance <= MAX_STATION_DISTANCE_KM + DISTANCE_EPSILON_KM && distance < nearestDistance) {
                nearestDistance = distance;
                nearest = station;
            }
        }
        return nearest;
    }

    private static double distanceKm(double lat1, double lon1, double lat2, double lon2) {
        double deltaLat = Math.toRadians(lat2 - lat1);
        double deltaLon = Math.toRadians(lon2 - lon1);
        double sinLat = Math.sin(deltaLat / 2);
        double sinLon = Math.sin(deltaLon / 2);
        double a = sinLat * sinLat
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * sinLon * sinLon;
        return 2 * EARTH_RADIUS_KM * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    private static Instant truncateToTenMinutes(Instant takeoffAt) {
        long seconds = Math.floorDiv(takeoffAt.getEpochSecond(), TEN_MINUTE_SECONDS) * TEN_MINUTE_SECONDS;
        return Instant.ofEpochSecond(seconds);
    }

    private String observationUrl(String stationId, Instant boundary) {
        String minute = minuteText(boundary);
        return baseUrl + OBSERVATION_PATH + "?" + OBSERVATION_PARAMETERS
                + "&start=" + minute + "&end=" + minute + "&station_ids=" + stationId;
    }

    private String currentObservationUrl(String stationId, Instant now) {
        Instant end = truncateToTenMinutes(now);
        String startText = minuteText(end.minusSeconds(OBSERVATION_LOOKBACK_SECONDS));
        String endText = minuteText(end);
        return baseUrl + OBSERVATION_PATH + "?" + OBSERVATION_PARAMETERS
                + "&start=" + startText + "&end=" + endText + "&station_ids=" + stationId;
    }

    private static String minuteText(Instant instant) {
        return instant.toString().substring(0, MINUTE_TEXT_LENGTH);
    }

    private JsonNode getJson(String url, boolean backfill, boolean[] rateLimited) {
        rateLimited[0] = false;
        if (backfill) {
            paceBackfillRequest();
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMillis(timeoutMillis))
                .header("Accept", ACCEPT_HEADER)
                .GET()
                .build();
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == HTTP_RATE_LIMITED) {
                rateLimited[0] = true;
                LOGGER.warn("GeoSphere klima-v2-10min request was rate limited: {}", url);
                return null;
            }
            if (response.statusCode() != HTTP_OK) {
                LOGGER.warn("GeoSphere klima-v2-10min request returned HTTP {}: {}",
                        response.statusCode(), url);
                return null;
            }
            return objectMapper.readTree(response.body());
        } catch (IOException exception) {
            LOGGER.warn("GeoSphere klima-v2-10min request failed: {}", url, exception);
            return null;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            LOGGER.warn("GeoSphere klima-v2-10min request was interrupted: {}", url);
            return null;
        }
    }

    private void paceBackfillRequest() {
        long now = clock.millis();
        if (lastBackfillRequestMillis != null && backfillRequestIntervalMillis > 0) {
            long waitMillis = backfillRequestIntervalMillis - (now - lastBackfillRequestMillis);
            if (waitMillis > 0) {
                sleep(waitMillis);
                now = clock.millis();
            }
        }
        lastBackfillRequestMillis = now;
    }

    private void sleep(long millis) {
        try {
            if (sleeper == null) {
                Thread.sleep(millis);
            } else {
                sleeper.run();
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private static WeatherSuggestionResponse observationResponse(JsonNode root, String stationName,
            Instant boundary) {
        if (root == null) {
            return WeatherSuggestionResponse.unavailable();
        }
        try {
            return parseObservation(root, stationName, boundary);
        } catch (InvalidWeatherResponse exception) {
            LOGGER.warn("GeoSphere klima-v2-10min observation response for station {} at {} is malformed",
                    stationName, boundary);
            return WeatherSuggestionResponse.unavailable();
        }
    }

    private static WeatherSuggestionResponse currentResponse(JsonNode root, String stationName, Instant now) {
        if (root == null) {
            return WeatherSuggestionResponse.unavailable();
        }
        try {
            return parseCurrentObservation(root, stationName, now);
        } catch (InvalidWeatherResponse exception) {
            LOGGER.warn("GeoSphere klima-v2-10min current observation response for station {} is malformed",
                    stationName);
            return WeatherSuggestionResponse.unavailable();
        }
    }

    private static WeatherSuggestionResponse parseCurrentObservation(JsonNode root, String stationName,
            Instant now) {
        JsonNode timestamps = root.path("timestamps");
        int index = newestAtOrBefore(timestamps, now);
        if (index < 0) {
            LOGGER.info("GeoSphere klima-v2-10min returned no observation at or before {} for station {}",
                    now, stationName);
            return WeatherSuggestionResponse.unavailable();
        }
        JsonNode features = root.path("features");
        if (!hasFeature(features)) {
            LOGGER.warn("GeoSphere klima-v2-10min current observation response for station {} has no features",
                    stationName);
            return WeatherSuggestionResponse.unavailable();
        }
        JsonNode parameters = features.get(0).path("properties").path("parameters");
        if (!parameters.isObject()) {
            LOGGER.warn("GeoSphere klima-v2-10min current observation response for station {} has no parameters",
                    stationName);
            return WeatherSuggestionResponse.unavailable();
        }
        return currentParameters(parameters, stationName, index, timestamps.get(index).asText());
    }

    private static WeatherSuggestionResponse currentParameters(JsonNode parameters, String stationName,
            int index, String observedAt) {
        BigDecimal temperature = roundOneDecimal(readCurrentParameter(parameters, PARAMETER_TEMPERATURE, index));
        BigDecimal windSpeed = windKmh(readCurrentParameter(parameters, PARAMETER_WIND_SPEED, index));
        BigDecimal windGust = windKmh(readCurrentParameter(parameters, PARAMETER_WIND_GUST, index));
        Integer windDirection = windDirection(readCurrentParameter(parameters, PARAMETER_WIND_DIRECTION, index));
        BigDecimal airPressure = boundedDecimal(readCurrentParameter(parameters, PARAMETER_AIR_PRESSURE, index),
                AIR_PRESSURE_MIN, AIR_PRESSURE_MAX);
        BigDecimal humidity = boundedDecimal(readCurrentParameter(parameters, PARAMETER_HUMIDITY, index),
                HUMIDITY_MIN, HUMIDITY_MAX);
        Integer sunDuration = sunDurationSeconds(readCurrentParameter(parameters, PARAMETER_SUN_DURATION, index));
        if (!hasUsableParameter(temperature, windSpeed, windGust, windDirection, airPressure, humidity,
                sunDuration)) {
            LOGGER.info("GeoSphere klima-v2-10min observation for station {} at {} has no usable measurement",
                    stationName, observedAt);
            return WeatherSuggestionResponse.unavailable();
        }
        return new WeatherSuggestionResponse(true, stationName, observedAt, temperature, windSpeed, windGust,
                windDirection, airPressure, humidity, sunDuration, null, null, null);
    }

    private static int newestAtOrBefore(JsonNode timestamps, Instant now) {
        if (!timestamps.isArray() || timestamps.isEmpty()) {
            return -1;
        }
        int chosenIndex = -1;
        Instant chosenInstant = null;
        for (int index = 0; index < timestamps.size(); index++) {
            Instant parsed = requiredTimestamp(timestamps.get(index));
            if (!parsed.isAfter(now) && isNewer(parsed, chosenInstant)) {
                chosenIndex = index;
                chosenInstant = parsed;
            }
        }
        return chosenIndex;
    }

    private static Instant requiredTimestamp(JsonNode entry) {
        if (!entry.isTextual()) {
            throw new InvalidWeatherResponse();
        }
        Instant parsed = parseTimestamp(entry.asText());
        if (parsed == null) {
            throw new InvalidWeatherResponse();
        }
        return parsed;
    }

    private static boolean isNewer(Instant parsed, Instant chosen) {
        return chosen == null || parsed.isAfter(chosen);
    }

    private static BigDecimal readCurrentParameter(JsonNode parameters, String name, int index) {
        JsonNode parameter = parameters.path(name);
        if (parameter.isMissingNode() || parameter.isNull()) {
            return null;
        }
        if (!parameter.isObject()) {
            throw new InvalidWeatherResponse();
        }
        JsonNode data = parameter.path("data");
        if (data.isMissingNode() || data.isNull()) {
            return null;
        }
        if (!data.isArray()) {
            throw new InvalidWeatherResponse();
        }
        return readCurrentValue(data, index);
    }

    private static BigDecimal readCurrentValue(JsonNode data, int index) {
        if (index >= data.size()) {
            return null;
        }
        JsonNode value = data.get(index);
        if (value.isNull()) {
            return null;
        }
        if (!value.isNumber()) {
            throw new InvalidWeatherResponse();
        }
        return value.decimalValue();
    }

    private static WeatherSuggestionResponse parseObservation(JsonNode root, String stationName,
            Instant boundary) {
        String observedAt = matchingTimestamp(root.path("timestamps"), boundary);
        if (observedAt == null) {
            LOGGER.info("GeoSphere klima-v2-10min returned no observation for station {} at {}",
                    stationName, boundary);
            return WeatherSuggestionResponse.unavailable();
        }
        JsonNode features = root.path("features");
        if (!hasFeature(features)) {
            LOGGER.warn("GeoSphere klima-v2-10min observation response for station {} at {} has no features",
                    stationName, boundary);
            return WeatherSuggestionResponse.unavailable();
        }
        return parseParameters(features.get(0).path("properties").path("parameters"), stationName, observedAt);
    }

    private static boolean hasFeature(JsonNode features) {
        return features.isArray() && !features.isEmpty();
    }

    private static WeatherSuggestionResponse parseParameters(JsonNode parameters, String stationName,
            String observedAt) {
        if (!parameters.isObject()) {
            LOGGER.warn("GeoSphere klima-v2-10min observation response for station {} at {} has no parameters",
                    stationName, observedAt);
            return WeatherSuggestionResponse.unavailable();
        }
        BigDecimal temperature = roundOneDecimal(readParameter(parameters, PARAMETER_TEMPERATURE));
        BigDecimal windSpeed = windKmh(readParameter(parameters, PARAMETER_WIND_SPEED));
        BigDecimal windGust = windKmh(readParameter(parameters, PARAMETER_WIND_GUST));
        Integer windDirection = windDirection(readParameter(parameters, PARAMETER_WIND_DIRECTION));
        BigDecimal airPressure = boundedDecimal(readParameter(parameters, PARAMETER_AIR_PRESSURE),
                AIR_PRESSURE_MIN, AIR_PRESSURE_MAX);
        BigDecimal humidity = boundedDecimal(readParameter(parameters, PARAMETER_HUMIDITY),
                HUMIDITY_MIN, HUMIDITY_MAX);
        Integer sunDuration = sunDurationSeconds(readParameter(parameters, PARAMETER_SUN_DURATION));
        if (!hasUsableParameter(temperature, windSpeed, windGust, windDirection, airPressure, humidity,
                sunDuration)) {
            LOGGER.info("GeoSphere klima-v2-10min observation for station {} at {} has no usable measurement",
                    stationName, observedAt);
            return WeatherSuggestionResponse.unavailable();
        }
        return new WeatherSuggestionResponse(true, stationName, observedAt, temperature, windSpeed, windGust,
                windDirection, airPressure, humidity, sunDuration, null, null, null);
    }

    private static boolean hasUsableParameter(Object... values) {
        for (Object value : values) {
            if (value != null) {
                return true;
            }
        }
        return false;
    }

    private static String matchingTimestamp(JsonNode timestamps, Instant boundary) {
        if (!timestamps.isArray() || timestamps.isEmpty()) {
            return null;
        }
        for (JsonNode timestamp : timestamps) {
            if (!timestamp.isTextual()) {
                throw new InvalidWeatherResponse();
            }
            String text = timestamp.asText();
            Instant parsed = parseTimestamp(text);
            if (boundary.equals(parsed)) {
                return text;
            }
        }
        return null;
    }

    private static Instant parseTimestamp(String text) {
        try {
            return GeoSphereTimestamps.parse(text);
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private static BigDecimal readParameter(JsonNode parameters, String name) {
        JsonNode parameter = parameters.path(name);
        if (parameter.isMissingNode() || parameter.isNull()) {
            return null;
        }
        return readParameterData(parameter);
    }

    private static BigDecimal readParameterData(JsonNode parameter) {
        if (!parameter.isObject()) {
            throw new InvalidWeatherResponse();
        }
        JsonNode data = parameter.path("data");
        if (!data.isArray()) {
            throw new InvalidWeatherResponse();
        }
        if (data.isEmpty()) {
            return null;
        }
        return readFirstValue(data.get(0));
    }

    private static BigDecimal readFirstValue(JsonNode value) {
        if (value.isNull()) {
            return null;
        }
        if (!value.isNumber()) {
            throw new InvalidWeatherResponse();
        }
        return value.decimalValue();
    }

    private static BigDecimal roundOneDecimal(BigDecimal value) {
        return value == null ? null : value.setScale(DECIMAL_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal boundedDecimal(BigDecimal value, BigDecimal min, BigDecimal max) {
        BigDecimal rounded = roundOneDecimal(value);
        return rounded != null && inRange(rounded, min, max) ? rounded : null;
    }

    private static Integer sunDurationSeconds(BigDecimal value) {
        if (value == null) {
            return null;
        }
        BigDecimal rounded = value.setScale(0, RoundingMode.HALF_UP);
        return inRange(rounded, SUN_DURATION_MIN, SUN_DURATION_MAX) ? rounded.intValueExact() : null;
    }

    private static boolean inRange(BigDecimal value, BigDecimal min, BigDecimal max) {
        return value.compareTo(min) >= 0 && value.compareTo(max) <= 0;
    }

    private static BigDecimal windKmh(BigDecimal metersPerSecond) {
        return metersPerSecond == null
                ? null
                : metersPerSecond.multiply(WIND_SPEED_FACTOR).setScale(DECIMAL_SCALE, RoundingMode.HALF_UP);
    }

    private static Integer windDirection(BigDecimal degrees) {
        if (degrees == null) {
            return null;
        }
        try {
            int rounded = degrees.setScale(0, RoundingMode.HALF_UP).intValueExact();
            return Math.floorMod(rounded, FULL_CIRCLE_DEGREES);
        } catch (ArithmeticException exception) {
            throw new InvalidWeatherResponse();
        }
    }

    private static final class InvalidWeatherResponse extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
