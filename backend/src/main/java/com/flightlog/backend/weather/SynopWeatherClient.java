package com.flightlog.backend.weather;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flightlog.backend.flight.WeatherCategory;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class SynopWeatherClient {
    private static final Logger LOGGER = LoggerFactory.getLogger(SynopWeatherClient.class);
    private static final String STATION_FILTER_PATH = "/station/historical/synop-v1-1h/filter?is_active=true";
    private static final String OBSERVATION_PATH = "/station/historical/synop-v1-1h";
    private static final String OBSERVATION_PARAMETERS = "parameters=N,ww,VV";
    private static final String TIMESTAMP_PATTERN = "yyyy-MM-dd'T'HH:mm";
    private static final String PARAMETER_CLOUD_COVER = "N";
    private static final String PARAMETER_PRESENT_WEATHER = "ww";
    private static final String PARAMETER_VISIBILITY = "VV";
    private static final String ACCEPT_HEADER = "application/json";
    private static final long HOUR_SECONDS = 3600L;
    private static final long OBSERVATION_LOOKBACK_SECONDS = 6L * 3600L;
    private static final double EARTH_RADIUS_KM = 6371.0;
    private static final double MAX_STATION_DISTANCE_KM = 50.0;
    private static final double DISTANCE_EPSILON_KM = 1e-9;
    private static final int CLOUD_COVER_MAX = 9;
    private static final int CODE_MIN = 0;
    private static final int CODE_MAX = 99;
    private static final int FOG_PRESENT_WEATHER_MIN = 40;
    private static final int FOG_PRESENT_WEATHER_MAX = 49;
    private static final int FOG_VISIBILITY_MAX = 9;
    private static final int SUNNY_CLOUD_MAX = 2;
    private static final int CLOUDY_CLOUD_MAX = 6;
    private static final int VERY_CLOUDY_CLOUD_MAX = 8;
    private static final int HTTP_OK = 200;
    private static final Duration STATION_CACHE_DURATION = Duration.ofHours(1);

    private final String baseUrl;
    private final long timeoutMillis;
    private final Clock clock;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final DateTimeFormatter timestampFormatter = DateTimeFormatter.ofPattern(TIMESTAMP_PATTERN)
            .withZone(ZoneOffset.UTC);
    private JsonNode cachedStations;
    private Instant stationCacheExpiry;

    @Autowired
    public SynopWeatherClient(
            @Value("${flightlog.weather.geosphere.base-url:https://dataset.api.hub.geosphere.at/v1}")
            String baseUrl,
            @Value("${flightlog.weather.geosphere.timeout-millis:5000}") long timeoutMillis) {
        this(baseUrl, timeoutMillis, Clock.systemUTC());
    }

    public SynopWeatherClient(String baseUrl, long timeoutMillis, Clock clock) {
        String trimmed = baseUrl.trim();
        this.baseUrl = trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
        this.timeoutMillis = timeoutMillis;
        this.clock = clock;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(timeoutMillis))
                .build();
    }

    public SynopWeatherSuggestion suggest(double latitude, double longitude, Instant takeoffAt) {
        JsonNode stations = activeStations();
        JsonNode station = nearestStation(stations, latitude, longitude);
        if (station == null) {
            LOGGER.info("No active GeoSphere synop-v1-1h station within {} km of {}, {}",
                    MAX_STATION_DISTANCE_KM, latitude, longitude);
            return SynopWeatherSuggestion.none();
        }
        Instant boundary = truncateToHour(takeoffAt);
        JsonNode fetched = getJson(observationUrl(station.path("id").asText(), boundary));
        return observationSuggestion(fetched, station.path("name").asText(), boundary);
    }

    public SynopWeatherSuggestion current(double latitude, double longitude, Instant now) {
        JsonNode stations = activeStations();
        JsonNode station = nearestStation(stations, latitude, longitude);
        if (station == null) {
            LOGGER.info("No active GeoSphere synop-v1-1h station within {} km of {}, {}",
                    MAX_STATION_DISTANCE_KM, latitude, longitude);
            return SynopWeatherSuggestion.none();
        }
        JsonNode fetched = getJson(currentObservationUrl(station.path("id").asText(), now));
        return currentSuggestion(fetched, station.path("name").asText(), now);
    }

    private synchronized JsonNode activeStations() {
        Instant now = clock.instant();
        if (cachedStations != null && now.isBefore(stationCacheExpiry)) {
            return cachedStations;
        }
        JsonNode root = getJson(baseUrl + STATION_FILTER_PATH);
        JsonNode loaded = loadStations(root);
        if (loaded == null) {
            LOGGER.warn("GeoSphere synop-v1-1h station filter response is invalid");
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
        if (!station.isObject()) {
            return false;
        }
        JsonNode id = station.path("id");
        return id.isTextual() && !id.asText().isBlank() && station.path("name").isTextual()
                && station.path("lat").isNumber() && station.path("lon").isNumber();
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

    private static Instant truncateToHour(Instant takeoffAt) {
        long seconds = Math.floorDiv(takeoffAt.getEpochSecond(), HOUR_SECONDS) * HOUR_SECONDS;
        return Instant.ofEpochSecond(seconds);
    }

    private String observationUrl(String stationId, Instant boundary) {
        String hour = timestampFormatter.format(boundary);
        return baseUrl + OBSERVATION_PATH + "?" + OBSERVATION_PARAMETERS
                + "&start=" + hour + "&end=" + hour + "&station_ids=" + stationId;
    }

    private String currentObservationUrl(String stationId, Instant now) {
        Instant end = truncateToHour(now);
        String startText = timestampFormatter.format(end.minusSeconds(OBSERVATION_LOOKBACK_SECONDS));
        String endText = timestampFormatter.format(end);
        return baseUrl + OBSERVATION_PATH + "?" + OBSERVATION_PARAMETERS
                + "&start=" + startText + "&end=" + endText + "&station_ids=" + stationId;
    }

    private JsonNode getJson(String url) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMillis(timeoutMillis))
                .header("Accept", ACCEPT_HEADER)
                .GET()
                .build();
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != HTTP_OK) {
                LOGGER.warn("GeoSphere synop-v1-1h request returned HTTP {}: {}",
                        response.statusCode(), url);
                return null;
            }
            return objectMapper.readTree(response.body());
        } catch (IOException exception) {
            LOGGER.warn("GeoSphere synop-v1-1h request failed: {}", url, exception);
            return null;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            LOGGER.warn("GeoSphere synop-v1-1h request was interrupted: {}", url);
            return null;
        }
    }

    private static SynopWeatherSuggestion observationSuggestion(JsonNode root, String stationName,
            Instant boundary) {
        if (root == null) {
            return SynopWeatherSuggestion.none();
        }
        String observedAt = matchingTimestamp(root.path("timestamps"), boundary);
        if (observedAt == null) {
            LOGGER.info("GeoSphere synop-v1-1h returned no observation for station {} at {}",
                    stationName, boundary);
            return SynopWeatherSuggestion.none();
        }
        JsonNode features = root.path("features");
        if (!features.isArray() || features.isEmpty()) {
            LOGGER.warn("GeoSphere synop-v1-1h observation response for station {} at {} has no features",
                    stationName, boundary);
            return SynopWeatherSuggestion.none();
        }
        JsonNode parameters = features.get(0).path("properties").path("parameters");
        if (!parameters.isObject()) {
            LOGGER.warn("GeoSphere synop-v1-1h observation response for station {} at {} has no parameters",
                    stationName, boundary);
            return SynopWeatherSuggestion.none();
        }
        WeatherCategory category = deriveCategory(
                readCode(parameters, PARAMETER_CLOUD_COVER, CLOUD_COVER_MAX),
                readCode(parameters, PARAMETER_PRESENT_WEATHER, CODE_MAX),
                readCode(parameters, PARAMETER_VISIBILITY, CODE_MAX));
        if (category == null) {
            LOGGER.info("GeoSphere synop-v1-1h observation for station {} at {} has no usable weather category",
                    stationName, observedAt);
            return SynopWeatherSuggestion.none();
        }
        return new SynopWeatherSuggestion(category, stationName, observedAt);
    }

    private static SynopWeatherSuggestion currentSuggestion(JsonNode root, String stationName, Instant now) {
        if (root == null) {
            return SynopWeatherSuggestion.none();
        }
        try {
            return parseCurrentSuggestion(root, stationName, now);
        } catch (InvalidWeatherResponse exception) {
            LOGGER.warn("GeoSphere synop-v1-1h current observation response for station {} is malformed",
                    stationName);
            return SynopWeatherSuggestion.none();
        }
    }

    private static SynopWeatherSuggestion parseCurrentSuggestion(JsonNode root, String stationName, Instant now) {
        JsonNode timestamps = root.path("timestamps");
        int index = newestAtOrBefore(timestamps, now);
        if (index < 0) {
            LOGGER.info("GeoSphere synop-v1-1h returned no observation at or before {} for station {}",
                    now, stationName);
            return SynopWeatherSuggestion.none();
        }
        JsonNode features = root.path("features");
        if (!features.isArray() || features.isEmpty()) {
            LOGGER.warn("GeoSphere synop-v1-1h current observation response for station {} has no features",
                    stationName);
            return SynopWeatherSuggestion.none();
        }
        JsonNode parameters = features.get(0).path("properties").path("parameters");
        if (!parameters.isObject()) {
            LOGGER.warn("GeoSphere synop-v1-1h current observation response for station {} has no parameters",
                    stationName);
            return SynopWeatherSuggestion.none();
        }
        WeatherCategory category = deriveCategory(
                readCurrentCode(parameters, PARAMETER_CLOUD_COVER, CLOUD_COVER_MAX, index),
                readCurrentCode(parameters, PARAMETER_PRESENT_WEATHER, CODE_MAX, index),
                readCurrentCode(parameters, PARAMETER_VISIBILITY, CODE_MAX, index));
        if (category == null) {
            LOGGER.info("GeoSphere synop-v1-1h observation for station {} at {} has no usable weather category",
                    stationName, timestamps.get(index).asText());
            return SynopWeatherSuggestion.none();
        }
        return new SynopWeatherSuggestion(category, stationName, timestamps.get(index).asText());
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

    private static Integer readCurrentCode(JsonNode parameters, String name, int max, int index) {
        JsonNode parameter = parameters.path(name);
        if (parameter.isMissingNode() || parameter.isNull()) {
            return null;
        }
        if (!parameter.isObject()) {
            throw new InvalidWeatherResponse();
        }
        JsonNode data = currentData(parameter);
        if (data == null) {
            return null;
        }
        return currentCodeValue(data, max, index);
    }

    private static JsonNode currentData(JsonNode parameter) {
        JsonNode data = parameter.path("data");
        if (data.isMissingNode() || data.isNull()) {
            return null;
        }
        if (!data.isArray()) {
            throw new InvalidWeatherResponse();
        }
        return data;
    }

    private static Integer currentCodeValue(JsonNode data, int max, int index) {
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
        return wholeCode(value, max);
    }

    private static String matchingTimestamp(JsonNode timestamps, Instant boundary) {
        if (!timestamps.isArray()) {
            return null;
        }
        for (JsonNode timestamp : timestamps) {
            if (!timestamp.isTextual()) {
                return null;
            }
            String text = timestamp.asText();
            if (boundary.equals(parseTimestamp(text))) {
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

    private static WeatherCategory deriveCategory(Integer cloudCover, Integer presentWeather,
            Integer visibility) {
        if (hasFogSignal(presentWeather, visibility)) {
            return WeatherCategory.FOG;
        }
        return cloudCategory(cloudCover);
    }

    private static boolean hasFogSignal(Integer presentWeather, Integer visibility) {
        return isFogPresentWeather(presentWeather) || isFogVisibility(presentWeather, visibility);
    }

    private static boolean isFogPresentWeather(Integer presentWeather) {
        return presentWeather != null
                && presentWeather >= FOG_PRESENT_WEATHER_MIN && presentWeather <= FOG_PRESENT_WEATHER_MAX;
    }

    private static boolean isFogVisibility(Integer presentWeather, Integer visibility) {
        return presentWeather == null && visibility != null && visibility <= FOG_VISIBILITY_MAX;
    }

    private static WeatherCategory cloudCategory(Integer cloudCover) {
        if (cloudCover == null) {
            return null;
        }
        if (cloudCover <= SUNNY_CLOUD_MAX) {
            return WeatherCategory.SUNNY;
        }
        if (cloudCover <= CLOUDY_CLOUD_MAX) {
            return WeatherCategory.CLOUDY;
        }
        if (cloudCover <= VERY_CLOUDY_CLOUD_MAX) {
            return WeatherCategory.VERY_CLOUDY;
        }
        return null;
    }

    private static Integer readCode(JsonNode parameters, String name, int max) {
        JsonNode value = firstDataValue(parameters.path(name));
        if (value == null) {
            return null;
        }
        return wholeCode(value, max);
    }

    private static JsonNode firstDataValue(JsonNode parameter) {
        if (!parameter.isObject()) {
            return null;
        }
        JsonNode data = parameter.path("data");
        if (!data.isArray() || data.isEmpty()) {
            return null;
        }
        return data.get(0);
    }

    private static Integer wholeCode(JsonNode value, int max) {
        if (!value.isNumber()) {
            return null;
        }
        BigDecimal decimal = value.decimalValue().stripTrailingZeros();
        if (decimal.scale() > 0 || !fitsInt(decimal)) {
            return null;
        }
        int code = decimal.intValueExact();
        return code >= CODE_MIN && code <= max ? code : null;
    }

    private static boolean fitsInt(BigDecimal value) {
        return value.compareTo(BigDecimal.valueOf(Integer.MIN_VALUE)) >= 0
                && value.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) <= 0;
    }

    private static final class InvalidWeatherResponse extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
