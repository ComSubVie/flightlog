package com.flightlog.backend.flight;

import com.flightlog.backend.model.ModelResponse;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Schema(requiredProperties = {"id", "pilotId", "airfieldId", "modelId", "modelImageUrl", "batteryIds",
        "takeoffAt", "durationSeconds", "takeoffLandingCount", "event", "batteryConnectionMode", "purpose",
        "weather", "temperatureCelsius", "windSpeedKmh", "windGustKmh", "windDirectionDegrees", "airPressureHpa",
        "humidityPercent", "sunDurationSeconds", "weatherCategory", "energyUsedWh", "fuelUsedMl",
        "motorRunTimeSeconds"})
public record FlightResponse(Long id, Long pilotId,
        @Schema(types = {"integer", "null"}) Long airfieldId, Long modelId, String modelImageUrl,
        List<Long> batteryIds,
        @Schema(description = "Stored takeoff time at microsecond precision.") Instant takeoffAt,
        Integer durationSeconds,
        @Schema(minimum = "1", maximum = "2147483647") Integer takeoffLandingCount,
        @Schema(types = {"string", "null"}) String event,
        @Schema(types = {"string", "null"}) BatteryConnectionMode batteryConnectionMode,
        @Schema(types = {"string", "null"}, description = FlightContext.PURPOSE_DESCRIPTION)
        FlightPurpose purpose,
        @Schema(types = {"string", "null"}, maxLength = FlightContext.WEATHER_MAX_LENGTH,
                description = FlightContext.WEATHER_DESCRIPTION)
        String weather,
        @Schema(types = {"number", "null"}, minimum = "-100", maximum = "100",
                description = FlightContext.TEMPERATURE_DESCRIPTION)
        BigDecimal temperatureCelsius,
        @Schema(types = {"number", "null"}, minimum = "0", description = FlightContext.WIND_SPEED_DESCRIPTION)
        BigDecimal windSpeedKmh,
        @Schema(types = {"number", "null"}, minimum = "0", description = FlightContext.WIND_GUST_DESCRIPTION)
        BigDecimal windGustKmh,
        @Schema(types = {"integer", "null"}, format = "int32", minimum = "0", maximum = "359",
                description = FlightContext.WIND_DIRECTION_DESCRIPTION)
        Integer windDirectionDegrees,
        @Schema(types = {"number", "null"}, minimum = "0", maximum = "1500",
                description = FlightContext.AIR_PRESSURE_DESCRIPTION)
        BigDecimal airPressureHpa,
        @Schema(types = {"number", "null"}, minimum = "0", maximum = "100",
                description = FlightContext.HUMIDITY_DESCRIPTION)
        BigDecimal humidityPercent,
        @Schema(types = {"integer", "null"}, format = "int32", minimum = "0", maximum = "600",
                description = FlightContext.SUN_DURATION_DESCRIPTION)
        Integer sunDurationSeconds,
        @Schema(types = {"string", "null"}, description = FlightContext.WEATHER_CATEGORY_DESCRIPTION)
        WeatherCategory weatherCategory,
        @Schema(types = {"number", "null"}, description = FlightContext.ENERGY_USED_DESCRIPTION)
        BigDecimal energyUsedWh,
        @Schema(types = {"number", "null"}, description = FlightContext.FUEL_USED_DESCRIPTION)
        BigDecimal fuelUsedMl,
        @Schema(types = {"integer", "null"}, format = "int32", minimum = "1", maximum = "2147483647",
                description = FlightContext.MOTOR_RUN_TIME_DESCRIPTION)
        Integer motorRunTimeSeconds) {
    public static FlightResponse from(Flight flight, boolean canReadAirfield) {
        List<Long> batteryIds = flight.getBatteries().stream().map(battery -> battery.getId()).sorted().toList();
        Long modelId = flight.getModel().getId();
        return new FlightResponse(flight.getId(), flight.getPilot().getId(),
                canReadAirfield ? flight.getAirfield().getId() : null,
                modelId, ModelResponse.imageUrl(modelId), batteryIds, flight.getTakeoffAt(),
                flight.getDurationSeconds(), flight.getTakeoffLandingCount(), flight.getEvent(),
                flight.getBatteryConnectionMode(), flight.getPurpose(), flight.getWeather(),
                decimal(flight.getTemperatureCelsius()), decimal(flight.getWindSpeedKmh()),
                decimal(flight.getWindGustKmh()), flight.getWindDirectionDegrees(),
                decimal(flight.getAirPressureHpa()), decimal(flight.getHumidityPercent()),
                flight.getSunDurationSeconds(), FlightContext.weatherCategoryFromStored(flight.getWeatherCategory()),
                decimal(flight.getEnergyUsedWh()),
                decimal(flight.getFuelUsedMl()),
                flight.getMotorRunTimeSeconds());
    }

    private static BigDecimal decimal(String value) {
        return value == null ? null : new BigDecimal(value);
    }
}