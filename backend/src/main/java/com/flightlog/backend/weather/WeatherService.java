package com.flightlog.backend.weather;

import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.airfield.AirfieldRepository;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.flight.WeatherCategory;
import com.flightlog.backend.security.AccessPolicy;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WeatherService {
    private static final Logger LOGGER = LoggerFactory.getLogger(WeatherService.class);
    private static final String PARSE_ERROR = "Request could not be parsed";
    private static final String AIRFIELD_ID_ERROR = "airfieldId must be a positive integer";
    private static final String AIRFIELD_NOT_FOUND = "Airfield not found";

    private final AirfieldRepository airfieldRepository;
    private final AccessPolicy accessPolicy;
    private final GeosphereWeatherClient geosphereWeatherClient;
    private final SynopWeatherClient synopWeatherClient;
    private final AirfieldConditionsService airfieldConditionsService;

    public WeatherService(AirfieldRepository airfieldRepository, AccessPolicy accessPolicy,
            GeosphereWeatherClient geosphereWeatherClient, SynopWeatherClient synopWeatherClient,
            AirfieldConditionsService airfieldConditionsService) {
        this.airfieldRepository = airfieldRepository;
        this.accessPolicy = accessPolicy;
        this.geosphereWeatherClient = geosphereWeatherClient;
        this.synopWeatherClient = synopWeatherClient;
        this.airfieldConditionsService = airfieldConditionsService;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public WeatherSuggestionResponse suggestion(String airfieldId, String takeoffAt) {
        long id = parseAirfieldId(airfieldId);
        Instant time = parseTakeoffAt(takeoffAt);
        Airfield airfield = readableAirfield(id);
        WeatherSuggestionResponse response = combine(
                geosphereWeatherClient.suggest(airfield.getLatitude(), airfield.getLongitude(), time),
                synopWeatherClient.suggest(airfield.getLatitude(), airfield.getLongitude(), time));
        if (!response.available()) {
            LOGGER.info("No weather suggestion available for airfield {} at {}", id, time);
        }
        return response;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public AirfieldConditionsResponse airfieldConditions(String airfieldId) {
        long id = parseAirfieldId(airfieldId);
        return airfieldConditionsService.conditions(readableAirfield(id));
    }

    private Airfield readableAirfield(long id) {
        Airfield airfield = airfieldRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound(AIRFIELD_NOT_FOUND));
        if (!accessPolicy.canReadAirfield(airfield)) {
            throw ApiException.notFound(AIRFIELD_NOT_FOUND);
        }
        return airfield;
    }

    private static WeatherSuggestionResponse combine(WeatherSuggestionResponse numeric,
            SynopWeatherSuggestion synop) {
        boolean hasNumeric = hasNumericMeasurement(numeric);
        WeatherCategory category = synop.weatherCategory();
        if (!hasNumeric && category == null) {
            return WeatherSuggestionResponse.unavailable();
        }
        WeatherSuggestionResponse measurements = hasNumeric ? numeric : WeatherSuggestionResponse.unavailable();
        String categoryStationName = category == null ? null : synop.stationName();
        String categoryObservedAt = category == null ? null : synop.observedAt();
        return new WeatherSuggestionResponse(true, measurements.stationName(), measurements.observedAt(),
                measurements.temperatureCelsius(), measurements.windSpeedKmh(), measurements.windGustKmh(),
                measurements.windDirectionDegrees(), measurements.airPressureHpa(),
                measurements.humidityPercent(), measurements.sunDurationSeconds(), category,
                categoryStationName, categoryObservedAt);
    }

    private static boolean hasNumericMeasurement(WeatherSuggestionResponse numeric) {
        if (numeric == null) {
            return false;
        }
        return hasWindMeasurement(numeric) || hasOtherMeasurement(numeric);
    }

    private static boolean hasWindMeasurement(WeatherSuggestionResponse numeric) {
        return numeric.temperatureCelsius() != null || numeric.windSpeedKmh() != null
                || numeric.windGustKmh() != null || numeric.windDirectionDegrees() != null;
    }

    private static boolean hasOtherMeasurement(WeatherSuggestionResponse numeric) {
        return numeric.airPressureHpa() != null || numeric.humidityPercent() != null
                || numeric.sunDurationSeconds() != null;
    }

    private static long parseAirfieldId(String value) {
        if (value == null) {
            throw ApiException.badRequest(PARSE_ERROR);
        }
        String trimmed = value.trim();
        try {
            long id = Long.parseLong(trimmed);
            if (id <= 0) {
                throw ApiException.badRequest(AIRFIELD_ID_ERROR);
            }
            return id;
        } catch (NumberFormatException exception) {
            throw ApiException.badRequest(PARSE_ERROR);
        }
    }

    private static Instant parseTakeoffAt(String value) {
        if (value == null) {
            throw ApiException.badRequest(PARSE_ERROR);
        }
        try {
            return OffsetDateTime.parse(value.trim()).toInstant();
        } catch (DateTimeParseException exception) {
            throw ApiException.badRequest(PARSE_ERROR);
        }
    }
}
