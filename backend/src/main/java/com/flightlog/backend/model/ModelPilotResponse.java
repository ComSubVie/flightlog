package com.flightlog.backend.model;

import com.flightlog.backend.pilot.Pilot;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"id", "name"})
public record ModelPilotResponse(Long id, String name) {
    public static ModelPilotResponse from(Pilot pilot) {
        return new ModelPilotResponse(pilot.getId(), pilot.getName());
    }
}
