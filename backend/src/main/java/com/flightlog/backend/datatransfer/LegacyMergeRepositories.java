package com.flightlog.backend.datatransfer;

import com.flightlog.backend.airfield.AirfieldRepository;
import com.flightlog.backend.battery.BatteryRepository;
import com.flightlog.backend.flight.FlightRepository;
import com.flightlog.backend.model.AircraftModelRepository;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.user.UserAccountRepository;
import org.springframework.stereotype.Component;

@Component
public class LegacyMergeRepositories {
    private final LegacyPeopleRepositories people;
    private final LegacyResourceRepositories resources;
    private final LegacyFlightRepositories flightRepositories;

    public LegacyMergeRepositories(LegacyPeopleRepositories people, LegacyResourceRepositories resources,
            LegacyFlightRepositories flightRepositories) {
        this.people = people;
        this.resources = resources;
        this.flightRepositories = flightRepositories;
    }

    public UserAccountRepository users() {
        return people.users();
    }

    public PilotRepository pilots() {
        return people.pilots();
    }

    public AircraftModelRepository models() {
        return resources.models();
    }

    public BatteryRepository batteries() {
        return resources.batteries();
    }

    public AirfieldRepository airfields() {
        return resources.airfields();
    }

    public FlightRepository flights() {
        return flightRepositories.flights();
    }
}
