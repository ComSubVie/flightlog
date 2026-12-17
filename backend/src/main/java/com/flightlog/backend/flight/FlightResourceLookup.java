package com.flightlog.backend.flight;

import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.airfield.AirfieldRepository;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.battery.BatteryRepository;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.security.AccessPolicy;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class FlightResourceLookup {
    private final PilotRepository pilotRepository;
    private final AirfieldRepository airfieldRepository;
    private final BatteryRepository batteryRepository;

    public FlightResourceLookup(PilotRepository pilotRepository, AirfieldRepository airfieldRepository,
            BatteryRepository batteryRepository) {
        this.pilotRepository = pilotRepository;
        this.airfieldRepository = airfieldRepository;
        this.batteryRepository = batteryRepository;
    }

    public Pilot pilot(Long id) {
        return pilotRepository.findById(id).orElseThrow(() -> ApiException.notFound("Pilot not found"));
    }

    public Airfield airfield(Long id) {
        return airfieldRepository.findById(id).orElseThrow(() -> ApiException.notFound("Airfield not found"));
    }

    public boolean canReadAirfield(Long id, AccessPolicy accessPolicy) {
        return airfieldRepository.findById(id).filter(accessPolicy::canReadAirfield).isPresent();
    }

    public List<Battery> batteries(Set<Long> ids) {
        List<Battery> batteries = batteryRepository.findWithPilotsByIdIn(ids);
        if (batteries.size() != ids.size()) {
            throw ApiException.notFound("One or more batteries were not found");
        }
        return batteries;
    }
}