package com.flightlog.backend.datatransfer;

import com.flightlog.backend.flight.FlightRepository;
import org.springframework.stereotype.Component;

@Component
public class BackupFlightRepositories {
    private final FlightRepository flights;

    public BackupFlightRepositories(FlightRepository flights) {
        this.flights = flights;
    }

    public FlightRepository flights() {
        return flights;
    }

}
