package com.flightlog.backend.pilot;

import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.flight.FlightListParameters;
import com.flightlog.backend.flight.FlightRepository;
import com.flightlog.backend.flight.FlightSpecifications;
import com.flightlog.backend.flight.ResourceStatisticsCalculator;
import com.flightlog.backend.preference.UserPreferenceService;
import com.flightlog.backend.security.AccessPolicy;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PilotStatisticsService {
    private final PilotRepository pilotRepository;
    private final FlightRepository flightRepository;
    private final AccessPolicy accessPolicy;
    private final UserPreferenceService preferenceService;

    public PilotStatisticsService(PilotRepository pilotRepository, FlightRepository flightRepository,
            AccessPolicy accessPolicy, UserPreferenceService preferenceService) {
        this.pilotRepository = pilotRepository;
        this.flightRepository = flightRepository;
        this.accessPolicy = accessPolicy;
        this.preferenceService = preferenceService;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public PilotStatisticsResponse statistics(Long id) {
        Pilot pilot = pilotRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Pilot not found"));
        List<Flight> flights = matchingFlights(pilot.getId());
        var hidden = ResourceStatisticsCalculator.hiddenAirfieldIds(flights, accessPolicy);
        var zone = preferenceService.currentZone();
        var timeline = ResourceStatisticsCalculator.timeline(flights, zone);
        var daily = timeline.daily();
        long flightCount = flights.size();
        long totalDuration = flights.stream()
                .mapToLong(flight -> flight.getDurationSeconds().longValue()).sum();
        int currentYear = ResourceStatisticsCalculator.currentYear(zone);
        var summary = new PilotStatisticsSummaryResponse(
                ResourceStatisticsCalculator.averageSeconds(totalDuration, flightCount),
                ResourceStatisticsCalculator.firstFlightDate(daily),
                ResourceStatisticsCalculator.lastFlightDate(daily), currentYear,
                ResourceStatisticsCalculator.countInYear(daily, currentYear));
        var activity = new PilotStatisticsActivityResponse(timeline.monthly(), daily,
                ResourceStatisticsCalculator.longestStreakDays(daily),
                ResourceStatisticsCalculator.latestStreakDays(daily),
                ResourceStatisticsCalculator.busiestDay(daily));
        var airfields = ResourceStatisticsCalculator.airfieldRanking(flights, hidden);
        var footprint = new PilotStatisticsFootprintResponse(
                ResourceStatisticsCalculator.distinctModels(flights), (long) airfields.size(),
                ResourceStatisticsCalculator.mostUsedModel(flights, hidden),
                airfields.isEmpty() ? null : airfields.get(0),
                ResourceStatisticsCalculator.totalTakeoffs(flights),
                ResourceStatisticsCalculator.totalTakeoffs(flights));
        return new PilotStatisticsResponse(summary, activity, footprint);
    }

    private List<Flight> matchingFlights(Long pilotId) {
        FlightListParameters parameters = new FlightListParameters();
        parameters.setPilotId(pilotId);
        List<Flight> matching = flightRepository.findAll(FlightSpecifications.from(parameters));
        if (matching.isEmpty()) {
            return List.of();
        }
        List<Long> ids = matching.stream().map(Flight::getId).toList();
        return flightRepository.findWithAssociationsByIdIn(ids);
    }
}
