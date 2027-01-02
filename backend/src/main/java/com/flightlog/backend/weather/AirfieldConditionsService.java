package com.flightlog.backend.weather;

import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.flight.WeatherCategory;
import com.flightlog.backend.preference.UserPreferenceService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class AirfieldConditionsService {
    private static final Logger LOGGER = LoggerFactory.getLogger(AirfieldConditionsService.class);

    private final GeosphereWeatherClient geosphereWeatherClient;
    private final SynopWeatherClient synopWeatherClient;
    private final GeosphereForecastClient geosphereForecastClient;
    private final UserPreferenceService userPreferenceService;

    public AirfieldConditionsService(GeosphereWeatherClient geosphereWeatherClient,
            SynopWeatherClient synopWeatherClient, GeosphereForecastClient geosphereForecastClient,
            UserPreferenceService userPreferenceService) {
        this.geosphereWeatherClient = geosphereWeatherClient;
        this.synopWeatherClient = synopWeatherClient;
        this.geosphereForecastClient = geosphereForecastClient;
        this.userPreferenceService = userPreferenceService;
    }

    public AirfieldConditionsResponse conditions(Airfield airfield) {
        Instant now = Instant.now();
        double latitude = airfield.getLatitude();
        double longitude = airfield.getLongitude();
        WeatherSuggestionResponse current = geosphereWeatherClient.current(latitude, longitude, now);
        SynopWeatherSuggestion synop = synopWeatherClient.current(latitude, longitude, now);
        List<AirfieldForecastEntryResponse> forecast = geosphereForecastClient.forecast(latitude, longitude, now);
        AirfieldConditionsResponse response = combine(current, synop, forecast);
        if (!response.available()) {
            LOGGER.info("No airfield conditions available for airfield {} at {}", airfield.getId(), now);
        }
        return response;
    }

    private AirfieldConditionsResponse combine(WeatherSuggestionResponse current, SynopWeatherSuggestion synop,
            List<AirfieldForecastEntryResponse> forecast) {
        boolean hasNumeric = hasNumericMeasurement(current);
        WeatherCategory category = synop.weatherCategory();
        boolean available = hasNumeric || category != null;
        WeatherCategory responseCategory = available ? category : null;
        return new AirfieldConditionsResponse(available, userPreferenceService.currentZone().getId(),
                stationName(current, hasNumeric), observedAt(current, hasNumeric),
                temperature(current, hasNumeric), windSpeed(current, hasNumeric), windGust(current, hasNumeric),
                windDirection(current, hasNumeric), airPressure(current, hasNumeric), humidity(current, hasNumeric),
                sunDuration(current, hasNumeric), responseCategory,
                categoryStationName(synop, responseCategory), categoryObservedAt(synop, responseCategory),
                forecast == null ? List.of() : forecast);
    }

    private static boolean hasNumericMeasurement(WeatherSuggestionResponse current) {
        if (current == null) {
            return false;
        }
        return current.temperatureCelsius() != null || current.windSpeedKmh() != null
                || current.windGustKmh() != null || current.windDirectionDegrees() != null
                || hasOtherMeasurement(current);
    }

    private static boolean hasOtherMeasurement(WeatherSuggestionResponse current) {
        return current.airPressureHpa() != null || current.humidityPercent() != null
                || current.sunDurationSeconds() != null;
    }

    private static String stationName(WeatherSuggestionResponse current, boolean hasNumeric) {
        return hasNumeric && current != null ? current.stationName() : null;
    }

    private static String observedAt(WeatherSuggestionResponse current, boolean hasNumeric) {
        return hasNumeric && current != null ? current.observedAt() : null;
    }

    private static BigDecimal temperature(WeatherSuggestionResponse current, boolean hasNumeric) {
        return hasNumeric && current != null ? current.temperatureCelsius() : null;
    }

    private static BigDecimal windSpeed(WeatherSuggestionResponse current, boolean hasNumeric) {
        return hasNumeric && current != null ? current.windSpeedKmh() : null;
    }

    private static BigDecimal windGust(WeatherSuggestionResponse current, boolean hasNumeric) {
        return hasNumeric && current != null ? current.windGustKmh() : null;
    }

    private static Integer windDirection(WeatherSuggestionResponse current, boolean hasNumeric) {
        return hasNumeric && current != null ? current.windDirectionDegrees() : null;
    }

    private static BigDecimal airPressure(WeatherSuggestionResponse current, boolean hasNumeric) {
        return hasNumeric && current != null ? current.airPressureHpa() : null;
    }

    private static BigDecimal humidity(WeatherSuggestionResponse current, boolean hasNumeric) {
        return hasNumeric && current != null ? current.humidityPercent() : null;
    }

    private static Integer sunDuration(WeatherSuggestionResponse current, boolean hasNumeric) {
        return hasNumeric && current != null ? current.sunDurationSeconds() : null;
    }

    private static String categoryStationName(SynopWeatherSuggestion synop, WeatherCategory category) {
        return category == null || synop == null ? null : synop.stationName();
    }

    private static String categoryObservedAt(SynopWeatherSuggestion synop, WeatherCategory category) {
        return category == null || synop == null ? null : synop.observedAt();
    }
}
