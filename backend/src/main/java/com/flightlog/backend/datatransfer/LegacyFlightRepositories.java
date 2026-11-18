package com.flightlog.backend.datatransfer;

import com.flightlog.backend.flight.FlightRepository;
import org.springframework.stereotype.Component;

@Component
public class LegacyFlightRepositories {
    private final FlightRepository flights;

    public LegacyFlightRepositories(FlightRepository flights) {
        this.flights = flights;
    }

    public FlightRepository flights() {
        return flights;
    }

}
