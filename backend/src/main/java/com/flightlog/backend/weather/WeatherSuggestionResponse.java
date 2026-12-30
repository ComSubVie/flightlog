package com.flightlog.backend.weather;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

@Schema(requiredProperties = {"available", "stationName", "observedAt", "temperatureCelsius",
        "windSpeedKmh", "windGustKmh", "windDirectionDegrees", "airPressureHpa", "humidityPercent",
        "sunDurationSeconds"})
public record WeatherSuggestionResponse(
        @Schema(description = "True when a nearby active station provided usable weather values; false when no "
                + "suggestion is available, in which case every other property is null.")
        boolean available,
        @Schema(types = {"string", "null"},
                description = "Name of the selected active klima-v2-10min station, or null when no numeric "
                        + "weather measurement is available.")
        String stationName,
        @Schema(types = {"string", "null"}, format = "date-time",
                description = "Observation timestamp of the klima-v2-10min measurement returned by the provider, "
                        + "or null when no numeric weather measurement is available.")
        String observedAt,
        @Schema(types = {"number", "null"},
                description = "Temperature in degrees Celsius rounded half up to one decimal place, or null when "
                        + "the provider has no value or no suggestion is available.")
        BigDecimal temperatureCelsius,
        @Schema(types = {"number", "null"},
                description = "Wind speed in km/h converted from m/s and rounded half up to one decimal place, or "
                        + "null when the provider has no value or no suggestion is available.")
        BigDecimal windSpeedKmh,
        @Schema(types = {"number", "null"},
                description = "Wind gust in km/h converted from m/s and rounded half up to one decimal place, or "
                        + "null when the provider has no value or no suggestion is available.")
        BigDecimal windGustKmh,
        @Schema(types = {"integer", "null"}, format = "int32",
                description = "Wind direction in whole degrees from 0 through 359 rounded half up, or null when the "
                        + "provider has no value or no suggestion is available.")
        Integer windDirectionDegrees,
        @Schema(types = {"number", "null"},
                description = "Air pressure in hPa rounded half up to one decimal place, or null when the "
                        + "provider has no value or no suggestion is available.")
        BigDecimal airPressureHpa,
        @Schema(types = {"number", "null"},
                description = "Relative humidity in percent rounded half up to one decimal place, or null when the "
                        + "provider has no value or no suggestion is available.")
        BigDecimal humidityPercent,
        @Schema(types = {"integer", "null"}, format = "int32",
                description = "Sunshine duration in whole seconds rounded half up, or null when the provider has "
                        + "no value or no suggestion is available.")
        Integer sunDurationSeconds) {
    public static WeatherSuggestionResponse unavailable() {
        return new WeatherSuggestionResponse(false, null, null, null, null, null, null, null, null, null);
    }
}
