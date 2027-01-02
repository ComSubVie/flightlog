package com.flightlog.backend.flight;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.flightlog.backend.common.web.ApiException;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.media.Schema;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.cfg.JsonNodeFeature;
import tools.jackson.databind.json.JsonMapper;

/** Parses, validates, normalizes, and describes the optional flight context fields. */
public final class FlightContext {
    public static final int WEATHER_MAX_LENGTH = 200;
    public static final int WIND_DIRECTION_MAX = 359;
    public static final int MOTOR_RUN_TIME_MIN = 1;
    public static final int MOTOR_RUN_TIME_MAX = Integer.MAX_VALUE;
    public static final String PURPOSE_DESCRIPTION = "Optional flight purpose: TRAINING, COMPETITION, TEST, or "
            + "OTHER. Omission or null records no purpose; a correction replaces the stored value and omission "
            + "or null clears it.";
    public static final String WEATHER_DESCRIPTION = "Optional free-text weather, trimmed to at most 200 "
            + "characters; blank becomes null. Omission or null records no weather; a correction replaces the "
            + "stored value and omission or null clears it.";
    public static final String TEMPERATURE_DESCRIPTION = "Optional temperature in degrees Celsius from -100 through "
            + "100 inclusive, stored as an exact decimal JSON number; numeric strings and other non-number values "
            + "are rejected. Omission or null records no temperature; a correction replaces the stored value and "
            + "omission or null clears it.";
    public static final String WIND_SPEED_DESCRIPTION = "Optional wind speed in km/h, at least 0 with no maximum, "
            + "stored as an exact decimal JSON number; numeric strings and other non-number values are rejected. "
            + "Omission or null records no wind speed; a correction replaces the stored value and omission or "
            + "null clears it.";
    public static final String WIND_GUST_DESCRIPTION = "Optional wind gust in km/h, at least 0 with no maximum, "
            + "stored as an exact decimal JSON number; numeric strings and other non-number values are rejected. "
            + "Omission or null records no wind gust; a correction replaces the stored value and omission or "
            + "null clears it.";
    public static final String WIND_DIRECTION_DESCRIPTION = "Optional whole wind direction in degrees from 0 "
            + "through 359 inclusive, as a JSON integer; fractional numbers, numeric strings, and booleans are "
            + "rejected. Omission or null records no wind direction; a correction replaces the stored value and "
            + "omission or null clears it.";
    public static final String AIR_PRESSURE_DESCRIPTION = "Optional air pressure in hPa from 0 through 1500 "
            + "inclusive, stored as an exact decimal JSON number; numeric strings and other non-number values "
            + "are rejected. Omission or null records no air pressure; a correction replaces the stored value "
            + "and omission or null clears it.";
    public static final String HUMIDITY_DESCRIPTION = "Optional relative humidity in percent from 0 through 100 "
            + "inclusive, stored as an exact decimal JSON number; numeric strings and other non-number values "
            + "are rejected. Omission or null records no humidity; a correction replaces the stored value and "
            + "omission or null clears it.";
    public static final String SUN_DURATION_DESCRIPTION = "Optional sun duration in whole seconds from 0 through "
            + "600 inclusive, as a JSON integer; numeric strings, booleans, and fractional numbers are rejected. "
            + "Omission or null records no sun duration; a correction replaces the stored value and omission or "
            + "null clears it.";
    public static final String WEATHER_CATEGORY_DESCRIPTION = "Optional weather category: SUNNY, CLOUDY, "
            + "VERY_CLOUDY, or FOG. Omission or null records no weather category; a correction replaces the stored "
            + "value and omission or null clears it.";
    public static final String ENERGY_USED_DESCRIPTION = "Optional energy used in watt-hours, strictly greater "
            + "than 0 with no maximum, stored as an exact decimal JSON number; numeric strings and other "
            + "non-number values are rejected. Omission or null records no energy used; a correction replaces the "
            + "stored value and omission or null clears it.";
    public static final String FUEL_USED_DESCRIPTION = "Optional fuel used in millilitres, strictly greater than 0 "
            + "with no maximum, stored as an exact decimal JSON number; numeric strings and other non-number "
            + "values are rejected. Omission or null records no fuel used; a correction replaces the stored value "
            + "and omission or null clears it.";
    public static final String MOTOR_RUN_TIME_DESCRIPTION = "Optional motor run time in whole seconds from 1 "
            + "through 2147483647 inclusive, as a JSON integer; numeric strings, booleans, and fractional numbers "
            + "are rejected. When durationSeconds is present, motorRunTimeSeconds must not be greater than "
            + "durationSeconds. Omission or null records no motor run time; a correction replaces the stored value "
            + "and omission or null clears it.";
    private static final BigDecimal TEMPERATURE_MIN = new BigDecimal("-100");
    private static final BigDecimal TEMPERATURE_MAX = new BigDecimal("100");
    private static final BigDecimal AIR_PRESSURE_MIN = BigDecimal.ZERO;
    private static final BigDecimal AIR_PRESSURE_MAX = new BigDecimal("1500");
    private static final BigDecimal HUMIDITY_MIN = BigDecimal.ZERO;
    private static final BigDecimal HUMIDITY_MAX = new BigDecimal("100");
    private static final int SUN_DURATION_MIN = 0;
    private static final int SUN_DURATION_MAX = 600;
    private static final String AIR_PRESSURE_ERROR = "Air pressure must be from 0 through 1500 hPa";
    private static final String HUMIDITY_ERROR = "Humidity must be from 0 through 100 percent";
    private static final String SUN_DURATION_ERROR = "Sun duration must be from 0 through 600 seconds";
    private static final String FIELD_PURPOSE = "purpose";
    private static final String FIELD_WEATHER = "weather";
    private static final String FIELD_TEMPERATURE = "temperatureCelsius";
    private static final String FIELD_WIND_SPEED = "windSpeedKmh";
    private static final String FIELD_WIND_GUST = "windGustKmh";
    private static final String FIELD_WIND_DIRECTION = "windDirectionDegrees";
    private static final String FIELD_AIR_PRESSURE = "airPressureHpa";
    private static final String FIELD_HUMIDITY = "humidityPercent";
    private static final String FIELD_SUN_DURATION = "sunDurationSeconds";
    private static final String FIELD_WEATHER_CATEGORY = "weatherCategory";
    private static final String FIELD_ENERGY_USED = "energyUsedWh";
    private static final String FIELD_FUEL_USED = "fuelUsedMl";
    private static final String FIELD_MOTOR_RUN_TIME = "motorRunTimeSeconds";
    private static final String PURPOSE_ERROR = "Purpose must be TRAINING, COMPETITION, TEST, or OTHER";
    private static final String WEATHER_CATEGORY_ERROR = "Weather category must be SUNNY, CLOUDY, VERY_CLOUDY, "
            + "or FOG";

    private FlightContext() {
    }

    public record Values(FlightPurpose purpose, String weather, BigDecimal temperatureCelsius,
            BigDecimal windSpeedKmh, BigDecimal windGustKmh, Integer windDirectionDegrees,
            BigDecimal airPressureHpa, BigDecimal humidityPercent, Integer sunDurationSeconds,
            WeatherCategory weatherCategory, BigDecimal energyUsedWh, BigDecimal fuelUsedMl,
            Integer motorRunTimeSeconds) {
        public String temperatureCelsiusText() {
            return decimalText(temperatureCelsius);
        }

        public String windSpeedKmhText() {
            return decimalText(windSpeedKmh);
        }

        public String windGustKmhText() {
            return decimalText(windGustKmh);
        }

        public String airPressureHpaText() {
            return decimalText(airPressureHpa);
        }

        public String humidityPercentText() {
            return decimalText(humidityPercent);
        }

        public String energyUsedWhText() {
            return decimalText(energyUsedWh);
        }

        public String fuelUsedMlText() {
            return decimalText(fuelUsedMl);
        }

        public String weatherCategoryName() {
            return weatherCategory == null ? null : weatherCategory.name();
        }

        private static String decimalText(BigDecimal value) {
            return value == null ? null : value.toPlainString();
        }
    }

    public static WeatherCategory weatherCategoryFromStored(String value) {
        return value == null ? null : WeatherCategory.valueOf(value);
    }

    public record Raw(JsonNode purpose, JsonNode weather, JsonNode temperatureCelsius, JsonNode windSpeedKmh,
            JsonNode windGustKmh, JsonNode windDirectionDegrees, JsonNode airPressureHpa, JsonNode humidityPercent,
            JsonNode sunDurationSeconds, JsonNode weatherCategory, JsonNode energyUsedWh, JsonNode fuelUsedMl,
            JsonNode motorRunTimeSeconds) {
    }

    public static Values normalizeRaw(Raw raw, Integer durationSeconds) {
        return normalize(new Values(
                parsePurpose(raw.purpose()),
                parseText(raw.weather(), FIELD_WEATHER, "Weather"),
                parseDecimal(raw.temperatureCelsius(), FIELD_TEMPERATURE, "Temperature"),
                parseDecimal(raw.windSpeedKmh(), FIELD_WIND_SPEED, "Wind speed"),
                parseDecimal(raw.windGustKmh(), FIELD_WIND_GUST, "Wind gust"),
                parseInteger(raw.windDirectionDegrees(), FIELD_WIND_DIRECTION, "Wind direction"),
                parseDecimal(raw.airPressureHpa(), FIELD_AIR_PRESSURE, "Air pressure"),
                parseDecimal(raw.humidityPercent(), FIELD_HUMIDITY, "Humidity"),
                parseInteger(raw.sunDurationSeconds(), FIELD_SUN_DURATION, "Sun duration"),
                parseWeatherCategory(raw.weatherCategory()),
                parseDecimal(raw.energyUsedWh(), FIELD_ENERGY_USED, "Energy used"),
                parseDecimal(raw.fuelUsedMl(), FIELD_FUEL_USED, "Fuel used"),
                parseInteger(raw.motorRunTimeSeconds(), FIELD_MOTOR_RUN_TIME, "Motor run time")),
                durationSeconds);
    }

    public static Values normalize(Values input, Integer durationSeconds) {
        return new Values(
                input.purpose(),
                normalizeWeather(input.weather()),
                requireTemperature(input.temperatureCelsius()),
                requireNonnegative(input.windSpeedKmh(), FIELD_WIND_SPEED, "Wind speed"),
                requireNonnegative(input.windGustKmh(), FIELD_WIND_GUST, "Wind gust"),
                requireDirection(input.windDirectionDegrees()),
                requireBounded(input.airPressureHpa(), AIR_PRESSURE_MIN, AIR_PRESSURE_MAX, FIELD_AIR_PRESSURE,
                        AIR_PRESSURE_ERROR),
                requireBounded(input.humidityPercent(), HUMIDITY_MIN, HUMIDITY_MAX, FIELD_HUMIDITY,
                        HUMIDITY_ERROR),
                requireBounded(input.sunDurationSeconds(), SUN_DURATION_MIN, SUN_DURATION_MAX,
                        FIELD_SUN_DURATION, SUN_DURATION_ERROR),
                input.weatherCategory(),
                requirePositive(input.energyUsedWh(), FIELD_ENERGY_USED, "Energy used", "Wh"),
                requirePositive(input.fuelUsedMl(), FIELD_FUEL_USED, "Fuel used", "ml"),
                requireMotorRunTime(input.motorRunTimeSeconds(), durationSeconds));
    }

    private static FlightPurpose parsePurpose(JsonNode node) {
        if (isNull(node)) {
            return null;
        }
        if (!node.isString()) {
            throw invalid(FIELD_PURPOSE, PURPOSE_ERROR);
        }
        try {
            return FlightPurpose.valueOf(node.stringValue());
        } catch (IllegalArgumentException exception) {
            throw invalid(FIELD_PURPOSE, PURPOSE_ERROR);
        }
    }

    private static WeatherCategory parseWeatherCategory(JsonNode node) {
        if (isNull(node)) {
            return null;
        }
        if (!node.isString()) {
            throw invalid(FIELD_WEATHER_CATEGORY, WEATHER_CATEGORY_ERROR);
        }
        try {
            return WeatherCategory.valueOf(node.stringValue());
        } catch (IllegalArgumentException exception) {
            throw invalid(FIELD_WEATHER_CATEGORY, WEATHER_CATEGORY_ERROR);
        }
    }

    private static String parseText(JsonNode node, String field, String label) {
        if (isNull(node)) {
            return null;
        }
        if (!node.isString()) {
            throw invalid(field, label + " must be a JSON string");
        }
        return node.stringValue();
    }

    private static BigDecimal parseDecimal(JsonNode node, String field, String label) {
        if (isNull(node)) {
            return null;
        }
        if (!node.isNumber()) {
            throw invalid(field, label + " must be a JSON number");
        }
        return node.decimalValue();
    }

    private static Integer parseInteger(JsonNode node, String field, String label) {
        if (isNull(node)) {
            return null;
        }
        if (!node.isIntegralNumber() || !node.canConvertToInt()) {
            throw invalid(field, label + " must be a JSON integer within the 32-bit range");
        }
        return node.intValue();
    }

    private static boolean isNull(JsonNode node) {
        return node == null || node.isNull();
    }

    private static String normalizeWeather(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > WEATHER_MAX_LENGTH) {
            throw invalid(FIELD_WEATHER, "Weather must be at most " + WEATHER_MAX_LENGTH + " characters");
        }
        return trimmed;
    }

    private static BigDecimal requireTemperature(BigDecimal value) {
        if (value == null) {
            return null;
        }
        if (value.compareTo(TEMPERATURE_MIN) < 0 || value.compareTo(TEMPERATURE_MAX) > 0) {
            throw invalid(FIELD_TEMPERATURE, "Temperature must be from -100 through 100 degrees Celsius");
        }
        return value;
    }

    private static BigDecimal requireNonnegative(BigDecimal value, String field, String label) {
        if (value != null && value.signum() < 0) {
            throw invalid(field, label + " must be at least 0");
        }
        return value;
    }

    private static BigDecimal requirePositive(BigDecimal value, String field, String label, String unit) {
        if (value != null && value.signum() <= 0) {
            throw invalid(field, label + " must be greater than 0 " + unit);
        }
        return value;
    }

    private static Integer requireDirection(Integer value) {
        if (value != null && (value < 0 || value > WIND_DIRECTION_MAX)) {
            throw invalid(FIELD_WIND_DIRECTION, "Wind direction must be from 0 through 359 degrees");
        }
        return value;
    }

    private static BigDecimal requireBounded(BigDecimal value, BigDecimal min, BigDecimal max, String field,
            String message) {
        if (value != null && (value.compareTo(min) < 0 || value.compareTo(max) > 0)) {
            throw invalid(field, message);
        }
        return value;
    }

    private static Integer requireBounded(Integer value, int min, int max, String field, String message) {
        if (value != null && (value < min || value > max)) {
            throw invalid(field, message);
        }
        return value;
    }

    private static Integer requireMotorRunTime(Integer value, Integer durationSeconds) {
        if (value == null) {
            return null;
        }
        if (value < MOTOR_RUN_TIME_MIN || value > MOTOR_RUN_TIME_MAX) {
            throw invalid(FIELD_MOTOR_RUN_TIME, "Motor run time must be from 1 through 2147483647 seconds");
        }
        if (durationSeconds != null && value > durationSeconds) {
            throw invalid(FIELD_MOTOR_RUN_TIME, "Motor run time must not be greater than durationSeconds");
        }
        return value;
    }

    private static ApiException invalid(String field, String message) {
        return ApiException.badRequest(message, field, message);
    }

    /** Keeps JSON decimal tokens exact when they are read into JsonNode request fields. */
    @Component
    static final class ExactJsonNodeCustomizer implements JsonMapperBuilderCustomizer {
        @Override
        public void customize(JsonMapper.Builder builder) {
            builder.enable(JsonNodeFeature.USE_BIG_DECIMAL_FOR_FLOATS);
        }
    }

    /** Adds the nullable enum members to the generated purpose and weather category schema properties. */
    @Component
    static final class FlightContextSchemaCustomizer implements OpenApiCustomizer {
        private static final List<String> SCHEMAS = List.of("FlightRequest", "FlightResponse", "FlightRecord",
                "WeatherSuggestionResponse", "AirfieldConditionsResponse", "AirfieldForecastEntryResponse");
        private static final List<String> ENUM_PROPERTIES = List.of(FIELD_PURPOSE, FIELD_WEATHER_CATEGORY);
        private static final List<String> POSITIVE_PROPERTIES = List.of("energyUsedWh", "fuelUsedMl");

        @Override
        public void customise(OpenAPI openApi) {
            if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) {
                return;
            }
            for (String name : SCHEMAS) {
                Schema<?> schema = openApi.getComponents().getSchemas().get(name);
                for (String field : ENUM_PROPERTIES) {
                    appendNullEnumValue(schema, field);
                }
                requireStrictlyPositive(schema);
            }
        }

        private void requireStrictlyPositive(Schema<?> owner) {
            if (owner == null || owner.getProperties() == null) {
                return;
            }
            for (String field : POSITIVE_PROPERTIES) {
                Object value = owner.getProperties().get(field);
                if (value instanceof Schema<?> property) {
                    property.setMinimum(null);
                    property.setExclusiveMinimumValue(BigDecimal.ZERO);
                }
            }
        }

        private void appendNullEnumValue(Schema<?> owner, String field) {
            Schema<?> property = enumProperty(owner, field);
            if (property == null || property.getEnum() == null || property.getEnum().contains(null)) {
                return;
            }
            setEnumWithNull(property);
        }

        private Schema<?> enumProperty(Schema<?> owner, String field) {
            if (owner == null || owner.getProperties() == null) {
                return null;
            }
            Object value = owner.getProperties().get(field);
            return value instanceof Schema<?> schema ? schema : null;
        }

        @SuppressWarnings("unchecked")
        private void setEnumWithNull(Schema<?> property) {
            List<Object> values = new ArrayList<>((List<Object>) property.getEnum());
            values.add(null);
            ((Schema<Object>) property).setEnum(values);
        }
    }

    public static final class StrictDecimalDeserializer extends JsonDeserializer<BigDecimal> {
        @Override
        public BigDecimal deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            JsonToken token = parser.currentToken();
            if (token == JsonToken.VALUE_NULL) {
                return null;
            }
            if (token == JsonToken.VALUE_NUMBER_INT || token == JsonToken.VALUE_NUMBER_FLOAT) {
                return parser.getDecimalValue();
            }
            throw MismatchedInputException.from(parser, BigDecimal.class,
                    "Flight context decimal must be a JSON number");
        }
    }

    public static final class StrictIntegerDeserializer extends JsonDeserializer<Integer> {
        @Override
        public Integer deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            JsonToken token = parser.currentToken();
            if (token == JsonToken.VALUE_NULL) {
                return null;
            }
            if (token != JsonToken.VALUE_NUMBER_INT || parser.getNumberType() != JsonParser.NumberType.INT) {
                throw MismatchedInputException.from(parser, Integer.class,
                        "Flight context integer must be a 32-bit JSON integer");
            }
            return parser.getIntValue();
        }
    }

    public static final class StrictTextDeserializer extends JsonDeserializer<String> {
        @Override
        public String deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            JsonToken token = parser.currentToken();
            if (token == JsonToken.VALUE_NULL) {
                return null;
            }
            if (token != JsonToken.VALUE_STRING) {
                throw MismatchedInputException.from(parser, String.class, "Weather must be a JSON string");
            }
            return parser.getText();
        }
    }

    public static final class StrictPurposeDeserializer extends JsonDeserializer<FlightPurpose> {
        @Override
        public FlightPurpose deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            JsonToken token = parser.currentToken();
            if (token == JsonToken.VALUE_NULL) {
                return null;
            }
            if (token != JsonToken.VALUE_STRING) {
                throw MismatchedInputException.from(parser, FlightPurpose.class, PURPOSE_ERROR);
            }
            try {
                return FlightPurpose.valueOf(parser.getText());
            } catch (IllegalArgumentException exception) {
                throw MismatchedInputException.from(parser, FlightPurpose.class, PURPOSE_ERROR);
            }
        }
    }

    public static final class StrictWeatherCategoryDeserializer extends JsonDeserializer<WeatherCategory> {
        @Override
        public WeatherCategory deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            JsonToken token = parser.currentToken();
            if (token == JsonToken.VALUE_NULL) {
                return null;
            }
            if (token != JsonToken.VALUE_STRING) {
                throw MismatchedInputException.from(parser, WeatherCategory.class, WEATHER_CATEGORY_ERROR);
            }
            try {
                return WeatherCategory.valueOf(parser.getText());
            } catch (IllegalArgumentException exception) {
                throw MismatchedInputException.from(parser, WeatherCategory.class, WEATHER_CATEGORY_ERROR);
            }
        }
    }
}
