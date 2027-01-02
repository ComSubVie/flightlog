package com.flightlog.backend.weather;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flightlog.backend.flight.WeatherCategory;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class GeosphereForecastClient {
    private static final Logger LOGGER = LoggerFactory.getLogger(GeosphereForecastClient.class);
    private static final String FORECAST_PATH = "/timeseries/forecast/nwp-v2-1h-1km";
    private static final String FORECAST_PARAMETERS = "parameters=2t,10u,10v,10fg,tcc,tp";
    private static final String PARAMETER_TEMPERATURE = "2t";
    private static final String PARAMETER_U_WIND = "10u";
    private static final String PARAMETER_V_WIND = "10v";
    private static final String PARAMETER_GUST = "10fg";
    private static final String PARAMETER_CLOUD_COVER = "tcc";
    private static final String PARAMETER_PRECIPITATION = "tp";
    private static final String ACCEPT_HEADER = "application/json";
    private static final long HOUR_SECONDS = 3600L;
    private static final int FORECAST_HOURS = 12;
    private static final int HTTP_OK = 200;
    private static final int DECIMAL_SCALE = 1;
    private static final int FULL_CIRCLE_DEGREES = 360;
    private static final int TIMESTAMP_PREFIX_LENGTH = 16;
    private static final BigDecimal WIND_SPEED_FACTOR = new BigDecimal("3.6");
    private static final BigDecimal CLOUD_PERCENT_MIN = BigDecimal.ZERO;
    private static final BigDecimal CLOUD_PERCENT_MAX = new BigDecimal("100");
    private static final BigDecimal CLOUD_EIGHTHS_FACTOR = new BigDecimal("8");
    private static final int SUNNY_CLOUD_MAX = 2;
    private static final int CLOUDY_CLOUD_MAX = 6;
    private static final int VERY_CLOUDY_CLOUD_MAX = 8;

    private final String baseUrl;
    private final long timeoutMillis;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    public GeosphereForecastClient(
            @Value("${flightlog.weather.geosphere.base-url:https://dataset.api.hub.geosphere.at/v1}")
            String baseUrl,
            @Value("${flightlog.weather.geosphere.timeout-millis:5000}") long timeoutMillis) {
        String trimmed = baseUrl.trim();
        this.baseUrl = trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
        this.timeoutMillis = timeoutMillis;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(timeoutMillis))
                .build();
    }

    public List<AirfieldForecastEntryResponse> forecast(double latitude, double longitude, Instant now) {
        JsonNode root = getJson(forecastUrl(latitude, longitude, now));
        if (root == null) {
            return List.of();
        }
        try {
            return parseForecast(root, now);
        } catch (IllegalArgumentException exception) {
            LOGGER.warn("GeoSphere nwp-v2-1h-1km forecast response could not be parsed");
            return List.of();
        }
    }

    private String forecastUrl(double latitude, double longitude, Instant now) {
        Instant start = truncateToHour(now).plusSeconds(HOUR_SECONDS);
        String startText = hourText(start);
        String endText = hourText(start.plusSeconds(FORECAST_HOURS * HOUR_SECONDS));
        String latLon = BigDecimal.valueOf(latitude).toPlainString() + ","
                + BigDecimal.valueOf(longitude).toPlainString();
        return baseUrl + FORECAST_PATH + "?" + FORECAST_PARAMETERS + "&lat_lon=" + latLon
                + "&start=" + startText + "&end=" + endText;
    }

    private static Instant truncateToHour(Instant instant) {
        long seconds = Math.floorDiv(instant.getEpochSecond(), HOUR_SECONDS) * HOUR_SECONDS;
        return Instant.ofEpochSecond(seconds);
    }

    private static String hourText(Instant instant) {
        return instant.toString().substring(0, TIMESTAMP_PREFIX_LENGTH);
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
                LOGGER.warn("GeoSphere nwp-v2-1h-1km forecast request returned HTTP {}: {}",
                        response.statusCode(), url);
                return null;
            }
            return objectMapper.readTree(response.body());
        } catch (IOException exception) {
            LOGGER.warn("GeoSphere nwp-v2-1h-1km forecast request failed: {}", url, exception);
            return null;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            LOGGER.warn("GeoSphere nwp-v2-1h-1km forecast request was interrupted: {}", url);
            return null;
        }
    }

    private static List<AirfieldForecastEntryResponse> parseForecast(JsonNode root, Instant now) {
        JsonNode timestamps = root.path("timestamps");
        if (!timestamps.isArray() || timestamps.isEmpty()) {
            throw new IllegalArgumentException();
        }
        JsonNode parameters = forecastParameters(root);
        List<Integer> indices = futureIndices(timestamps, now);
        List<AirfieldForecastEntryResponse> entries = new ArrayList<>();
        for (int position = 0; position < indices.size() && entries.size() < FORECAST_HOURS; position++) {
            int index = indices.get(position);
            AirfieldForecastEntryResponse entry = forecastEntry(parameters, index,
                    timestamps.get(index).asText());
            if (hasAnyValue(entry)) {
                entries.add(entry);
            }
        }
        return entries;
    }

    private static JsonNode forecastParameters(JsonNode root) {
        JsonNode features = root.path("features");
        if (!features.isArray() || features.isEmpty()) {
            throw new IllegalArgumentException();
        }
        JsonNode parameters = features.get(0).path("properties").path("parameters");
        if (!parameters.isObject()) {
            throw new IllegalArgumentException();
        }
        return parameters;
    }

    private static List<Integer> futureIndices(JsonNode timestamps, Instant now) {
        List<Integer> indices = new ArrayList<>();
        for (int index = 0; index < timestamps.size(); index++) {
            JsonNode node = timestamps.get(index);
            if (!node.isTextual()) {
                throw new IllegalArgumentException();
            }
            Instant parsed = parseTimestamp(node.asText());
            if (parsed.isAfter(now)) {
                insertAscending(indices, timestamps, index, parsed);
            }
        }
        return indices;
    }

    private static void insertAscending(List<Integer> indices, JsonNode timestamps, int index, Instant instant) {
        int position = indices.size();
        while (position > 0 && instant.isBefore(parseTimestamp(timestamps.get(indices.get(position - 1)).asText()))) {
            position--;
        }
        indices.add(position, index);
    }

    private static Instant parseTimestamp(String text) {
        try {
            return GeoSphereTimestamps.parse(text);
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException();
        }
    }

    private static AirfieldForecastEntryResponse forecastEntry(JsonNode parameters, int index, String forecastAt) {
        BigDecimal u = parameterValue(parameters, PARAMETER_U_WIND, index);
        BigDecimal v = parameterValue(parameters, PARAMETER_V_WIND, index);
        BigDecimal temperature = roundOneDecimal(parameterValue(parameters, PARAMETER_TEMPERATURE, index));
        BigDecimal windSpeed = windSpeedKmh(u, v);
        BigDecimal windGust = windKmh(parameterValue(parameters, PARAMETER_GUST, index));
        Integer windDirection = windDirection(u, v);
        WeatherCategory weatherCategory = forecastCategory(parameterValue(parameters, PARAMETER_CLOUD_COVER, index));
        BigDecimal precipitation = precipitationMm(parameterValue(parameters, PARAMETER_PRECIPITATION, index));
        return new AirfieldForecastEntryResponse(forecastAt, temperature, windSpeed, windGust, windDirection,
                weatherCategory, precipitation);
    }

    private static boolean hasAnyValue(AirfieldForecastEntryResponse entry) {
        return entry.temperatureCelsius() != null || entry.windSpeedKmh() != null
                || entry.windGustKmh() != null || entry.windDirectionDegrees() != null
                || hasRemainingValue(entry);
    }

    private static boolean hasRemainingValue(AirfieldForecastEntryResponse entry) {
        return entry.weatherCategory() != null || entry.precipitationMm() != null;
    }

    private static BigDecimal parameterValue(JsonNode parameters, String name, int index) {
        JsonNode parameter = parameters.path(name);
        if (parameter.isMissingNode() || parameter.isNull()) {
            return null;
        }
        if (!parameter.isObject()) {
            throw new IllegalArgumentException();
        }
        JsonNode data = parameter.path("data");
        if (data.isMissingNode() || data.isNull()) {
            return null;
        }
        if (!data.isArray()) {
            throw new IllegalArgumentException();
        }
        return dataValue(data, index);
    }

    private static BigDecimal dataValue(JsonNode data, int index) {
        if (index >= data.size()) {
            return null;
        }
        JsonNode value = data.get(index);
        if (value.isNull()) {
            return null;
        }
        if (!value.isNumber()) {
            throw new IllegalArgumentException();
        }
        return value.decimalValue();
    }

    private static BigDecimal roundOneDecimal(BigDecimal value) {
        return value == null ? null : value.setScale(DECIMAL_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal windSpeedKmh(BigDecimal u, BigDecimal v) {
        if (u == null || v == null) {
            return null;
        }
        double magnitude = Math.hypot(u.doubleValue(), v.doubleValue());
        return BigDecimal.valueOf(magnitude).multiply(WIND_SPEED_FACTOR)
                .setScale(DECIMAL_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal windKmh(BigDecimal metersPerSecond) {
        return roundOneDecimal(metersPerSecond == null
                ? null
                : metersPerSecond.multiply(WIND_SPEED_FACTOR));
    }

    private static Integer windDirection(BigDecimal u, BigDecimal v) {
        if (u == null || v == null) {
            return null;
        }
        if (u.signum() == 0 && v.signum() == 0) {
            return null;
        }
        double angle = Math.toDegrees(Math.atan2(-u.doubleValue(), -v.doubleValue()));
        double normalized = ((angle % FULL_CIRCLE_DEGREES) + FULL_CIRCLE_DEGREES) % FULL_CIRCLE_DEGREES;
        int rounded = BigDecimal.valueOf(normalized).setScale(0, RoundingMode.HALF_UP).intValueExact();
        return Math.floorMod(rounded, FULL_CIRCLE_DEGREES);
    }

    private static WeatherCategory forecastCategory(BigDecimal cloudCoverPercent) {
        if (cloudCoverPercent == null
                || cloudCoverPercent.compareTo(CLOUD_PERCENT_MIN) < 0
                || cloudCoverPercent.compareTo(CLOUD_PERCENT_MAX) > 0) {
            return null;
        }
        BigDecimal eighths = cloudCoverPercent.movePointLeft(2).multiply(CLOUD_EIGHTHS_FACTOR)
                .setScale(0, RoundingMode.HALF_UP);
        int whole = eighths.intValueExact();
        if (whole <= SUNNY_CLOUD_MAX) {
            return WeatherCategory.SUNNY;
        }
        if (whole <= CLOUDY_CLOUD_MAX) {
            return WeatherCategory.CLOUDY;
        }
        return whole <= VERY_CLOUDY_CLOUD_MAX ? WeatherCategory.VERY_CLOUDY : null;
    }

    private static BigDecimal precipitationMm(BigDecimal millimetres) {
        if (millimetres == null || millimetres.signum() < 0) {
            return null;
        }
        return roundOneDecimal(millimetres);
    }
}
