package com.flightlog.backend.datatransfer;

import com.flightlog.backend.airfield.AirfieldRepository;
import com.flightlog.backend.battery.BatteryRepository;
import com.flightlog.backend.model.AircraftModelRepository;
import org.springframework.stereotype.Component;

@Component
public class LegacyResourceRepositories {
    private final AircraftModelRepository models;
    private final BatteryRepository batteries;
    private final AirfieldRepository airfields;

    public LegacyResourceRepositories(AircraftModelRepository models, BatteryRepository batteries,
            AirfieldRepository airfields) {
        this.models = models;
        this.batteries = batteries;
        this.airfields = airfields;
    }

    public AircraftModelRepository models() {
        return models;
    }

    public BatteryRepository batteries() {
        return batteries;
    }

    public AirfieldRepository airfields() {
        return airfields;
    }
}
