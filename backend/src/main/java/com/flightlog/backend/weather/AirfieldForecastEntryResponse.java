package com.flightlog.backend.weather;

import com.flightlog.backend.flight.WeatherCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

@Schema(requiredProperties = {"forecastAt", "temperatureCelsius", "windSpeedKmh", "windGustKmh",
        "windDirectionDegrees", "weatherCategory", "precipitationMm"})
public record AirfieldForecastEntryResponse(
        @Schema(format = "date-time",
                description = "Forecast hour timestamp returned by the provider in ISO-8601 date-time text.")
        String forecastAt,
        @Schema(types = {"number", "null"},
                description = "Forecast temperature in degrees Celsius rounded half up to one decimal place, or "
                        + "null when the provider has no usable value.")
        BigDecimal temperatureCelsius,
        @Schema(types = {"number", "null"},
                description = "Forecast wind speed in km/h derived from the 10u and 10v components and rounded "
                        + "half up to one decimal place, or null when either component has no usable value.")
        BigDecimal windSpeedKmh,
        @Schema(types = {"number", "null"},
                description = "Forecast wind gust in km/h converted from m/s and rounded half up to one decimal "
                        + "place, or null when the provider has no usable value.")
        BigDecimal windGustKmh,
        @Schema(types = {"integer", "null"}, format = "int32",
                description = "Forecast wind direction in whole degrees from 0 through 359 rounded half up, "
                        + "derived from the 10u and 10v components, or null when either component has no usable "
                        + "value or both are zero.")
        Integer windDirectionDegrees,
        @Schema(types = {"string", "null"},
                description = "Forecast weather category derived from the provider total cloud cover tcc in "
                        + "percent mapped to cloud eighths: SUNNY for 0 through 2, CLOUDY for 3 through 6, and "
                        + "VERY_CLOUDY for 7 through 8; null when tcc is missing or outside 0 through 100. FOG is "
                        + "not derived because the forecast dataset has no visibility or present-weather signal.")
        WeatherCategory weatherCategory,
        @Schema(types = {"number", "null"},
                description = "Forecast precipitation in millimetres for the hour rounded half up to one decimal "
                        + "place, or null when the provider has no usable value.")
        BigDecimal precipitationMm) {
}
