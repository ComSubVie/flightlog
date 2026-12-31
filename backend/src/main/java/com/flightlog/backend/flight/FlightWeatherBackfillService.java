package com.flightlog.backend.flight;

import com.flightlog.backend.audit.AuditService;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.weather.GeosphereWeatherClient;
import com.flightlog.backend.weather.WeatherLookupResult;
import com.flightlog.backend.weather.WeatherSuggestionResponse;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FlightWeatherBackfillService {
    private final FlightRepository flightRepository;
    private final GeosphereWeatherClient weatherClient;
    private final BackfillUpdater updater;

    public FlightWeatherBackfillService(FlightRepository flightRepository,
            GeosphereWeatherClient weatherClient, BackfillUpdater updater) {
        this.flightRepository = flightRepository;
        this.weatherClient = weatherClient;
        this.updater = updater;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('ADMIN')")
    public FlightWeatherBackfillPreviewResponse preview() {
        return new FlightWeatherBackfillPreviewResponse(flightRepository.countFlightsWithMissingWeather());
    }

    @PreAuthorize("hasRole('ADMIN')")
    public FlightWeatherBackfillResponse apply() {
        List<Long> candidateIds = flightRepository.findIdsWithMissingWeatherOrderById();
        long attemptedCount = 0;
        long updatedCount = 0;
        long skippedCount = 0;
        boolean rateLimited = false;
        for (Long id : candidateIds) {
            Optional<Flight> candidate = flightRepository.findWithAssociationsById(id);
            if (candidate.isEmpty()) {
                continue;
            }
            attemptedCount++;
            WeatherLookupResult lookup = lookup(candidate.get());
            if (lookup.rateLimited()) {
                skippedCount++;
                rateLimited = true;
                break;
            }
            if (updater.applySuggestion(id, lookup.suggestion())) {
                updatedCount++;
            } else {
                skippedCount++;
            }
        }
        return new FlightWeatherBackfillResponse((long) candidateIds.size(), attemptedCount, updatedCount,
                skippedCount, rateLimited);
    }

    private WeatherLookupResult lookup(Flight flight) {
        return weatherClient.suggestForBackfill(flight.getAirfield().getLatitude(),
                flight.getAirfield().getLongitude(), flight.getTakeoffAt());
    }

    @Component
    static class BackfillUpdater {
        private final FlightRepository flightRepository;
        private final AuditService auditService;

        BackfillUpdater(FlightRepository flightRepository, AuditService auditService) {
            this.flightRepository = flightRepository;
            this.auditService = auditService;
        }

        @Transactional
        boolean applySuggestion(Long flightId, WeatherSuggestionResponse suggestion) {
            Optional<Flight> loaded = flightRepository.findForWeatherBackfillUpdate(flightId);
            return loaded.isPresent() && update(loaded.get(), suggestion);
        }

        private boolean update(Flight flight, WeatherSuggestionResponse suggestion) {
            FlightContext.Values current = currentValues(flight);
            FlightContext.Values merged = merge(current, suggestion);
            if (!changed(current, merged)) {
                return false;
            }
            FlightContext.Values normalized = normalize(merged, flight.getDurationSeconds());
            if (normalized == null) {
                return false;
            }
            flight.setFlightContext(normalized);
            flightRepository.save(flight);
            auditService.record(EntityType.FLIGHT, flight.getId(), "FLIGHT_CORRECTED",
                    "Weather suggestion applied");
            return true;
        }

        private static FlightContext.Values normalize(FlightContext.Values values, Integer durationSeconds) {
            try {
                return FlightContext.normalize(values, durationSeconds);
            } catch (ApiException exception) {
                return null;
            }
        }

        private static FlightContext.Values currentValues(Flight flight) {
            return new FlightContext.Values(flight.getPurpose(), flight.getWeather(),
                    decimal(flight.getTemperatureCelsius()), decimal(flight.getWindSpeedKmh()),
                    decimal(flight.getWindGustKmh()), flight.getWindDirectionDegrees(),
                    decimal(flight.getAirPressureHpa()), decimal(flight.getHumidityPercent()),
                    flight.getSunDurationSeconds(),
                    FlightContext.weatherCategoryFromStored(flight.getWeatherCategory()),
                    decimal(flight.getEnergyUsedWh()), decimal(flight.getFuelUsedMl()),
                    flight.getMotorRunTimeSeconds());
        }

        private static FlightContext.Values merge(FlightContext.Values current,
                WeatherSuggestionResponse suggestion) {
            return new FlightContext.Values(current.purpose(), current.weather(),
                    fill(current.temperatureCelsius(), suggestion.temperatureCelsius()),
                    fill(current.windSpeedKmh(), suggestion.windSpeedKmh()),
                    fill(current.windGustKmh(), suggestion.windGustKmh()),
                    fill(current.windDirectionDegrees(), suggestion.windDirectionDegrees()),
                    fill(current.airPressureHpa(), suggestion.airPressureHpa()),
                    fill(current.humidityPercent(), suggestion.humidityPercent()),
                    fill(current.sunDurationSeconds(), suggestion.sunDurationSeconds()),
                    current.weatherCategory(), current.energyUsedWh(), current.fuelUsedMl(),
                    current.motorRunTimeSeconds());
        }

        private static <T> T fill(T current, T suggested) {
            return current == null ? suggested : current;
        }

        private static boolean changed(FlightContext.Values current, FlightContext.Values merged) {
            return changedDecimals(current, merged) || changedIntegers(current, merged);
        }

        private static boolean changedDecimals(FlightContext.Values current, FlightContext.Values merged) {
            return current.temperatureCelsius() != merged.temperatureCelsius()
                    || current.windSpeedKmh() != merged.windSpeedKmh()
                    || current.windGustKmh() != merged.windGustKmh()
                    || current.airPressureHpa() != merged.airPressureHpa()
                    || current.humidityPercent() != merged.humidityPercent();
        }

        private static boolean changedIntegers(FlightContext.Values current, FlightContext.Values merged) {
            return current.windDirectionDegrees() != merged.windDirectionDegrees()
                    || current.sunDurationSeconds() != merged.sunDurationSeconds();
        }

        private static BigDecimal decimal(String value) {
            return value == null ? null : new BigDecimal(value);
        }
    }
}
