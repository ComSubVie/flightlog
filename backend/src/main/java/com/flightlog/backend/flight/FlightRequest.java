package com.flightlog.backend.flight;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;
import tools.jackson.databind.JsonNode;

@Schema(requiredProperties = {
        "pilotId", "airfieldId", "modelId", "batteryIds", "takeoffAt", "durationSeconds"
})
@ValidAirfieldReferencePresence
public class FlightRequest {
    @NotNull
    private Long pilotId;

    @Schema(types = {"integer", "null"})
    private Long airfieldId;

    @NotNull
    private Long modelId;

    @NotNull
    @Schema(description = "Battery IDs; an empty array is allowed.")
    private Set<@NotNull Long> batteryIds;

    @NotNull
    @Schema(description = "Rounded to the nearest microsecond before overlap checks and storage. "
            + "Half-microseconds round toward the later instant.")
    private Instant takeoffAt;

    @NotNull
    @Positive
    @Schema(minimum = "1")
    private Integer durationSeconds;

    @PositiveTakeoffLandingCount
    @Schema(types = {"integer", "null"}, minimum = "1", maximum = "2147483647", defaultValue = "1")
    private Object takeoffLandingCount;

    @Size(max = 2000)
    @Schema(types = {"string", "null"})
    private String event;

    @Schema(types = {"string", "null"},
            description = "SERIES or PARALLEL. Omission or null preserves legacy unspecified mode, including "
                    + "multi-battery requests; compatibility and parallel-layout mismatches are advisory.")
    private BatteryConnectionMode batteryConnectionMode;

    @Schema(implementation = FlightPurpose.class, types = {"string", "null"},
            description = FlightContext.PURPOSE_DESCRIPTION)
    private JsonNode purpose;

    @Schema(implementation = String.class, types = {"string", "null"},
            maxLength = FlightContext.WEATHER_MAX_LENGTH, description = FlightContext.WEATHER_DESCRIPTION)
    private JsonNode weather;

    @Schema(implementation = BigDecimal.class, types = {"number", "null"}, minimum = "-100", maximum = "100",
            description = FlightContext.TEMPERATURE_DESCRIPTION)
    private JsonNode temperatureCelsius;

    @Schema(implementation = BigDecimal.class, types = {"number", "null"}, minimum = "0",
            description = FlightContext.WIND_SPEED_DESCRIPTION)
    private JsonNode windSpeedKmh;

    @Schema(implementation = BigDecimal.class, types = {"number", "null"}, minimum = "0",
            description = FlightContext.WIND_GUST_DESCRIPTION)
    private JsonNode windGustKmh;

    @Schema(implementation = Integer.class, types = {"integer", "null"}, format = "int32", minimum = "0",
            maximum = "359", description = FlightContext.WIND_DIRECTION_DESCRIPTION)
    private JsonNode windDirectionDegrees;

    @Schema(implementation = BigDecimal.class, types = {"number", "null"}, minimum = "0", maximum = "1500",
            description = FlightContext.AIR_PRESSURE_DESCRIPTION)
    private JsonNode airPressureHpa;

    @Schema(implementation = BigDecimal.class, types = {"number", "null"}, minimum = "0", maximum = "100",
            description = FlightContext.HUMIDITY_DESCRIPTION)
    private JsonNode humidityPercent;

    @Schema(implementation = Integer.class, types = {"integer", "null"}, format = "int32", minimum = "0",
            maximum = "600", description = FlightContext.SUN_DURATION_DESCRIPTION)
    private JsonNode sunDurationSeconds;

    @Schema(implementation = WeatherCategory.class, types = {"string", "null"},
            description = FlightContext.WEATHER_CATEGORY_DESCRIPTION)
    private JsonNode weatherCategory;

    @Schema(implementation = BigDecimal.class, types = {"number", "null"},
            description = FlightContext.ENERGY_USED_DESCRIPTION)
    private JsonNode energyUsedWh;

    @Schema(implementation = BigDecimal.class, types = {"number", "null"},
            description = FlightContext.FUEL_USED_DESCRIPTION)
    private JsonNode fuelUsedMl;

    @Schema(implementation = Integer.class, types = {"integer", "null"}, format = "int32", minimum = "1",
            maximum = "2147483647", description = FlightContext.MOTOR_RUN_TIME_DESCRIPTION)
    private JsonNode motorRunTimeSeconds;

    private boolean airfieldIdPresent;

    @JsonProperty("pilotId")
    public Long pilotId() {
        return pilotId;
    }

    @JsonProperty("airfieldId")
    public Long airfieldId() {
        return airfieldId;
    }

    @JsonProperty("modelId")
    public Long modelId() {
        return modelId;
    }

    @JsonProperty("batteryIds")
    public Set<Long> batteryIds() {
        return batteryIds;
    }

    @JsonProperty("takeoffAt")
    public Instant takeoffAt() {
        return takeoffAt;
    }

    @JsonProperty("durationSeconds")
    public Integer durationSeconds() {
        return durationSeconds;
    }

    @JsonProperty("takeoffLandingCount")
    public Object takeoffLandingCount() {
        return takeoffLandingCount;
    }

    @JsonProperty("event")
    public String event() {
        return event;
    }

    @JsonProperty("batteryConnectionMode")
    public BatteryConnectionMode batteryConnectionMode() {
        return batteryConnectionMode;
    }

    @JsonProperty("purpose")
    public JsonNode purpose() {
        return purpose;
    }

    @JsonProperty("weather")
    public JsonNode weather() {
        return weather;
    }

    @JsonProperty("temperatureCelsius")
    public JsonNode temperatureCelsius() {
        return temperatureCelsius;
    }

    @JsonProperty("windSpeedKmh")
    public JsonNode windSpeedKmh() {
        return windSpeedKmh;
    }

    @JsonProperty("windGustKmh")
    public JsonNode windGustKmh() {
        return windGustKmh;
    }

    @JsonProperty("windDirectionDegrees")
    public JsonNode windDirectionDegrees() {
        return windDirectionDegrees;
    }

    @JsonProperty("airPressureHpa")
    public JsonNode airPressureHpa() {
        return airPressureHpa;
    }

    @JsonProperty("humidityPercent")
    public JsonNode humidityPercent() {
        return humidityPercent;
    }

    @JsonProperty("sunDurationSeconds")
    public JsonNode sunDurationSeconds() {
        return sunDurationSeconds;
    }

    @JsonProperty("weatherCategory")
    public JsonNode weatherCategory() {
        return weatherCategory;
    }

    @JsonProperty("energyUsedWh")
    public JsonNode energyUsedWh() {
        return energyUsedWh;
    }

    @JsonProperty("fuelUsedMl")
    public JsonNode fuelUsedMl() {
        return fuelUsedMl;
    }

    @JsonProperty("motorRunTimeSeconds")
    public JsonNode motorRunTimeSeconds() {
        return motorRunTimeSeconds;
    }

    public boolean airfieldIdPresent() {
        return airfieldIdPresent;
    }

    @JsonSetter("pilotId")
    public void setPilotId(Long value) {
        pilotId = value;
    }

    @JsonSetter("airfieldId")
    public void setAirfieldId(Long value) {
        airfieldIdPresent = true;
        airfieldId = value;
    }

    @JsonSetter("modelId")
    public void setModelId(Long value) {
        modelId = value;
    }

    @JsonSetter("batteryIds")
    public void setBatteryIds(Set<@NotNull Long> value) {
        batteryIds = value;
    }

    @JsonSetter("takeoffAt")
    public void setTakeoffAt(Instant value) {
        takeoffAt = value;
    }

    @JsonSetter("durationSeconds")
    public void setDurationSeconds(Integer value) {
        durationSeconds = value;
    }

    @JsonSetter("takeoffLandingCount")
    public void setTakeoffLandingCount(Object value) {
        takeoffLandingCount = value;
    }

    @JsonSetter("event")
    public void setEvent(String value) {
        event = value;
    }

    @JsonSetter("batteryConnectionMode")
    public void setBatteryConnectionMode(BatteryConnectionMode value) {
        batteryConnectionMode = value;
    }

    @JsonSetter("purpose")
    public void setPurpose(JsonNode value) {
        purpose = value;
    }

    @JsonSetter("weather")
    public void setWeather(JsonNode value) {
        weather = value;
    }

    @JsonSetter("temperatureCelsius")
    public void setTemperatureCelsius(JsonNode value) {
        temperatureCelsius = value;
    }

    @JsonSetter("windSpeedKmh")
    public void setWindSpeedKmh(JsonNode value) {
        windSpeedKmh = value;
    }

    @JsonSetter("windGustKmh")
    public void setWindGustKmh(JsonNode value) {
        windGustKmh = value;
    }

    @JsonSetter("windDirectionDegrees")
    public void setWindDirectionDegrees(JsonNode value) {
        windDirectionDegrees = value;
    }

    @JsonSetter("airPressureHpa")
    public void setAirPressureHpa(JsonNode value) {
        airPressureHpa = value;
    }

    @JsonSetter("humidityPercent")
    public void setHumidityPercent(JsonNode value) {
        humidityPercent = value;
    }

    @JsonSetter("sunDurationSeconds")
    public void setSunDurationSeconds(JsonNode value) {
        sunDurationSeconds = value;
    }

    @JsonSetter("weatherCategory")
    public void setWeatherCategory(JsonNode value) {
        weatherCategory = value;
    }

    @JsonSetter("energyUsedWh")
    public void setEnergyUsedWh(JsonNode value) {
        energyUsedWh = value;
    }

    @JsonSetter("fuelUsedMl")
    public void setFuelUsedMl(JsonNode value) {
        fuelUsedMl = value;
    }

    @JsonSetter("motorRunTimeSeconds")
    public void setMotorRunTimeSeconds(JsonNode value) {
        motorRunTimeSeconds = value;
    }

    public Integer normalizedTakeoffLandingCount() {
        return takeoffLandingCount == null ? 1 : (Integer) takeoffLandingCount;
    }

    public FlightContext.Raw flightContext() {
        return new FlightContext.Raw(purpose, weather, temperatureCelsius, windSpeedKmh, windGustKmh,
                windDirectionDegrees, airPressureHpa, humidityPercent, sunDurationSeconds, weatherCategory,
                energyUsedWh, fuelUsedMl, motorRunTimeSeconds);
    }
}
