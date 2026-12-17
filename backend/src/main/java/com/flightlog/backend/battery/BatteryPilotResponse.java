package com.flightlog.backend.battery;

import com.flightlog.backend.pilot.Pilot;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"id", "name"})
public record BatteryPilotResponse(Long id, String name) {
    public static BatteryPilotResponse from(Pilot pilot) {
        return new BatteryPilotResponse(pilot.getId(), pilot.getName());
    }
}
