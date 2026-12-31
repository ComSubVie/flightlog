package com.flightlog.backend.weather;

import com.flightlog.backend.flight.WeatherCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

@Schema(requiredProperties = {"available", "stationName", "observedAt", "temperatureCelsius",
        "windSpeedKmh", "windGustKmh", "windDirectionDegrees", "airPressureHpa", "humidityPercent",
        "sunDurationSeconds", "weatherCategory", "weatherCategoryStationName", "weatherCategoryObservedAt"})
public record WeatherSuggestionResponse(
        @Schema(description = "True when at least one nearby active station provided a usable weather measurement "
                + "or weather category; false when no suggestion is available, in which case every other property "
                + "is null.")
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
        Integer sunDurationSeconds,
        @Schema(types = {"string", "null"},
                description = "Derived weather category from the nearest active SYNOP station: FOG when ww is 40 "
                        + "through 49, or when ww is missing and decoded VV visibility is below 1000 metres; "
                        + "otherwise SUNNY for 0 through 2 cloud eighths, CLOUDY for 3 through 6, and "
                        + "VERY_CLOUDY for 7 through 8; null when no category is available.")
        WeatherCategory weatherCategory,
        @Schema(types = {"string", "null"},
                description = "Name of the selected active SYNOP station that supplied weatherCategory, or null "
                        + "when weatherCategory is null.")
        String weatherCategoryStationName,
        @Schema(types = {"string", "null"}, format = "date-time",
                description = "SYNOP observation timestamp that supplied weatherCategory, or null when "
                        + "weatherCategory is null.")
        String weatherCategoryObservedAt) {
    public static WeatherSuggestionResponse unavailable() {
        return new WeatherSuggestionResponse(false, null, null, null, null, null, null, null, null, null, null,
                null, null);
    }
}
