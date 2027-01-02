package com.flightlog.backend.weather;

import com.flightlog.backend.flight.WeatherCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

@Schema(requiredProperties = {"available", "timezone", "stationName", "observedAt", "temperatureCelsius",
        "windSpeedKmh", "windGustKmh", "windDirectionDegrees", "airPressureHpa", "humidityPercent",
        "sunDurationSeconds", "weatherCategory", "weatherCategoryStationName", "weatherCategoryObservedAt",
        "forecast"})
public record AirfieldConditionsResponse(
        @Schema(description = "True when at least one current-condition measurement or the current weather "
                + "category is available; false when every other current-condition property is null, while "
                + "timezone and forecast stay unchanged.")
        boolean available,
        @Schema(description = "Preferred IANA timezone identifier of the caller used to display observation and "
                + "forecast times, or UTC when no preference is stored.")
        String timezone,
        @Schema(types = {"string", "null"},
                description = "Name of the selected active klima-v2-10min station for the current numeric "
                        + "measurements, or null when no current numeric measurement is available.")
        String stationName,
        @Schema(types = {"string", "null"}, format = "date-time",
                description = "Observation timestamp of the selected klima-v2-10min measurement, or null when no "
                        + "current numeric measurement is available.")
        String observedAt,
        @Schema(types = {"number", "null"},
                description = "Current temperature in degrees Celsius rounded half up to one decimal place, or "
                        + "null when the latest observation has no usable value.")
        BigDecimal temperatureCelsius,
        @Schema(types = {"number", "null"},
                description = "Current wind speed in km/h converted from m/s and rounded half up to one decimal "
                        + "place, or null when the latest observation has no usable value.")
        BigDecimal windSpeedKmh,
        @Schema(types = {"number", "null"},
                description = "Current wind gust in km/h converted from m/s and rounded half up to one decimal "
                        + "place, or null when the latest observation has no usable value.")
        BigDecimal windGustKmh,
        @Schema(types = {"integer", "null"}, format = "int32",
                description = "Current wind direction in whole degrees from 0 through 359 rounded half up, or "
                        + "null when the latest observation has no usable value.")
        Integer windDirectionDegrees,
        @Schema(types = {"number", "null"},
                description = "Current air pressure in hPa rounded half up to one decimal place, or null when "
                        + "the latest observation has no usable value.")
        BigDecimal airPressureHpa,
        @Schema(types = {"number", "null"},
                description = "Current relative humidity in percent rounded half up to one decimal place, or "
                        + "null when the latest observation has no usable value.")
        BigDecimal humidityPercent,
        @Schema(types = {"integer", "null"}, format = "int32",
                description = "Current sunshine duration in whole seconds rounded half up, or null when the "
                        + "latest observation has no usable value.")
        Integer sunDurationSeconds,
        @Schema(types = {"string", "null"},
                description = "Current weather category from the nearest active SYNOP station: FOG when ww is 40 "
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
        String weatherCategoryObservedAt,
        @Schema(description = "Hourly point forecast for the nearest nwp-v2-1h-1km grid point for the next 12 "
                + "hours in ascending time order; at most 12 entries, and an empty array when no usable forecast "
                + "entry is available.")
        List<AirfieldForecastEntryResponse> forecast) {
}
