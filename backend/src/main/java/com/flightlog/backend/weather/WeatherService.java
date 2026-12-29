package com.flightlog.backend.weather;

import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.airfield.AirfieldRepository;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.security.AccessPolicy;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WeatherService {
    private static final String PARSE_ERROR = "Request could not be parsed";
    private static final String AIRFIELD_ID_ERROR = "airfieldId must be a positive integer";
    private static final String AIRFIELD_NOT_FOUND = "Airfield not found";

    private final AirfieldRepository airfieldRepository;
    private final AccessPolicy accessPolicy;
    private final GeosphereWeatherClient geosphereWeatherClient;

    public WeatherService(AirfieldRepository airfieldRepository, AccessPolicy accessPolicy,
            GeosphereWeatherClient geosphereWeatherClient) {
        this.airfieldRepository = airfieldRepository;
        this.accessPolicy = accessPolicy;
        this.geosphereWeatherClient = geosphereWeatherClient;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public WeatherSuggestionResponse suggestion(String airfieldId, String takeoffAt) {
        long id = parseAirfieldId(airfieldId);
        Instant time = parseTakeoffAt(takeoffAt);
        Airfield airfield = airfieldRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound(AIRFIELD_NOT_FOUND));
        if (!accessPolicy.canReadAirfield(airfield)) {
            throw ApiException.notFound(AIRFIELD_NOT_FOUND);
        }
        return geosphereWeatherClient.suggest(airfield.getLatitude(), airfield.getLongitude(), time);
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
