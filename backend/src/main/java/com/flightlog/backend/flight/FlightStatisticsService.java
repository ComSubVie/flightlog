package com.flightlog.backend.flight;

import com.flightlog.backend.preference.UserPreferenceService;
import com.flightlog.backend.security.AccessPolicy;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FlightStatisticsService {
    private final FlightRepository flightRepository;
    private final FlightResourceLookup resourceLookup;
    private final AccessPolicy accessPolicy;
    private final UserPreferenceService preferenceService;

    public FlightStatisticsService(FlightRepository flightRepository, FlightResourceLookup resourceLookup,
            AccessPolicy accessPolicy, UserPreferenceService preferenceService) {
        this.flightRepository = flightRepository;
        this.resourceLookup = resourceLookup;
        this.accessPolicy = accessPolicy;
        this.preferenceService = preferenceService;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public FlightStatisticsResponse statistics(FlightListParameters filters) {
        if (filters.getAirfieldId() != null
                && !resourceLookup.canReadAirfield(filters.getAirfieldId(), accessPolicy)) {
            return FlightStatisticsResponse.empty();
        }
        List<Flight> matching = flightRepository.findAll(FlightSpecifications.from(filters));
        if (matching.isEmpty()) {
            return FlightStatisticsResponse.empty();
        }
        List<Long> ids = matching.stream().map(Flight::getId).toList();
        List<Flight> flights = flightRepository.findWithAssociationsByIdIn(ids);
        return FlightStatisticsResponse.from(flights, hiddenAirfieldIds(flights),
                preferenceService.currentZone());
    }

    private Set<Long> hiddenAirfieldIds(List<Flight> flights) {
        Set<Long> hidden = new HashSet<>();
        for (Flight flight : flights) {
            if (!accessPolicy.canReadAirfield(flight.getAirfield())) {
                hidden.add(flight.getAirfield().getId());
            }
        }
        return hidden;
    }
}
