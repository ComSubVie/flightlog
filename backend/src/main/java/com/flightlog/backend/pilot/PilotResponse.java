package com.flightlog.backend.pilot;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(requiredProperties = {"id", "name", "description", "registration", "managerIds"})
public record PilotResponse(Long id, String name, @Schema(types = {"string", "null"}) String description,
        @Schema(types = {"string", "null"}) String registration, List<Long> managerIds) {
    public static PilotResponse from(Pilot pilot) {
        List<Long> managerIds = pilot.getManagers().stream().map(manager -> manager.getId()).sorted().toList();
        return new PilotResponse(pilot.getId(), pilot.getName(), pilot.getDescription(), pilot.getRegistration(),
                managerIds);
    }
}