package com.flightlog.backend.dev;

import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.airfield.AirfieldRepository;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.flight.FlightRepository;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.pilot.Pilot;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;

@Service
public class DevSeedFlightImporter {
    private final AirfieldRepository airfieldRepository;
    private final FlightRepository flightRepository;

    public DevSeedFlightImporter(AirfieldRepository airfieldRepository, FlightRepository flightRepository) {
        this.airfieldRepository = airfieldRepository;
        this.flightRepository = flightRepository;
    }

    public void importRecords(DevSeedData data, Map<String, Pilot> pilots, Map<String, AircraftModel> models,
            Map<String, Battery> batteries) {
        Map<String, Airfield> airfields = new HashMap<>();
        for (DevSeedData.Airfield item : data.airfields()) {
            Airfield airfield = new Airfield(item.name(), item.latitude(), item.longitude());
            airfield.setTransferKey(item.key());
            airfields.put(item.key(), airfieldRepository.saveAndFlush(airfield));
        }

        for (DevSeedData.Flight item : data.flights()) {
            Set<Battery> linkedBatteries = new HashSet<>();
            item.references().batteryKeys().stream().map(batteries::get).forEach(linkedBatteries::add);
            Flight flight = new Flight(pilots.get(item.references().pilotKey()),
                    airfields.get(item.references().airfieldKey()), models.get(item.references().modelKey()),
                    linkedBatteries);
            flight.setTransferKey(item.key());
            flight.setFlightDetails(item.details().takeoffAt(), item.details().durationSeconds(),
                    item.details().takeoffLandingCount(), item.details().event(), null);
            flightRepository.saveAndFlush(flight);
        }
    }
}
