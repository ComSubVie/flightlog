package com.flightlog.backend.airfield;

import com.flightlog.backend.pilot.Pilot;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"pilotId", "pilotName"})
public record AirfieldShareResponse(Long pilotId, String pilotName) {
    public static AirfieldShareResponse from(Pilot pilot) {
        return new AirfieldShareResponse(pilot.getId(), pilot.getName());
    }
}
