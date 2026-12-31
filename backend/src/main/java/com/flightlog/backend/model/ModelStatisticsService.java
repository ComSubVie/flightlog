package com.flightlog.backend.model;

import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.flight.FlightListParameters;
import com.flightlog.backend.flight.FlightRepository;
import com.flightlog.backend.flight.FlightSpecifications;
import com.flightlog.backend.flight.ResourceStatisticsCalculator;
import com.flightlog.backend.maintenance.MaintenanceRepository;
import com.flightlog.backend.preference.UserPreferenceService;
import com.flightlog.backend.security.AccessPolicy;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ModelStatisticsService {
    private static final int DECIMAL_SCALE = 2;

    private final ModelService modelService;
    private final FlightRepository flightRepository;
    private final MaintenanceRepository maintenanceRepository;
    private final AccessPolicy accessPolicy;
    private final UserPreferenceService preferenceService;

    public ModelStatisticsService(ModelService modelService, FlightRepository flightRepository,
            MaintenanceRepository maintenanceRepository, AccessPolicy accessPolicy,
            UserPreferenceService preferenceService) {
        this.modelService = modelService;
        this.flightRepository = flightRepository;
        this.maintenanceRepository = maintenanceRepository;
        this.accessPolicy = accessPolicy;
        this.preferenceService = preferenceService;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public ModelStatisticsResponse statistics(Long id) {
        var model = modelService.findModel(id);
        List<Flight> flights = matchingFlights(id);
        var hidden = ResourceStatisticsCalculator.hiddenAirfieldIds(flights, accessPolicy);
        var timeline = ResourceStatisticsCalculator.timeline(flights, preferenceService.currentZone());
        var daily = timeline.daily();
        long flightCount = flights.size();
        long totalDuration = flights.stream()
                .mapToLong(flight -> flight.getDurationSeconds().longValue()).sum();
        var summary = new ModelStatisticsSummaryResponse(
                ResourceStatisticsCalculator.averageSeconds(totalDuration, flightCount),
                ResourceStatisticsCalculator.firstFlightDate(daily),
                ResourceStatisticsCalculator.lastFlightDate(daily),
                ModelStatisticsSummaryResponse.pilotFlightRows(flights, model.getPilots()));
        var lastMaintenance = maintenanceRepository.findFirstByModelIdOrderByDateDescIdDesc(id)
                .map(entry -> entry.getDate()).orElse(null);
        var activity = new ModelStatisticsActivityResponse(timeline.monthly(), lastMaintenance,
                ResourceStatisticsCalculator.flightsSince(daily, lastMaintenance));
        var airfields = ResourceStatisticsCalculator.airfieldRanking(flights, hidden);
        long takeoffs = ResourceStatisticsCalculator.totalTakeoffs(flights);
        long batteries = ResourceStatisticsCalculator.totalBatteries(flights);
        var footprint = new ModelStatisticsFootprintResponse(airfields,
                ResourceStatisticsCalculator.average(batteries, flightCount, DECIMAL_SCALE),
                ResourceStatisticsCalculator.average(takeoffs, flightCount, DECIMAL_SCALE),
                ResourceStatisticsCalculator.average(takeoffs, flightCount, DECIMAL_SCALE));
        return new ModelStatisticsResponse(summary, activity, footprint);
    }

    private List<Flight> matchingFlights(Long modelId) {
        FlightListParameters parameters = new FlightListParameters();
        parameters.setModelId(modelId);
        List<Flight> matching = flightRepository.findAll(FlightSpecifications.from(parameters));
        if (matching.isEmpty()) {
            return List.of();
        }
        List<Long> ids = matching.stream().map(Flight::getId).toList();
        return flightRepository.findWithAssociationsByIdIn(ids);
    }
}
