package com.flightlog.backend.pilot;

import java.util.List;

public record PilotResponse(Long id, String name, String description, String registration, List<Long> managerIds) {
    public static PilotResponse from(Pilot pilot) {
        List<Long> managerIds = pilot.getManagers().stream().map(manager -> manager.getId()).sorted().toList();
        return new PilotResponse(pilot.getId(), pilot.getName(), pilot.getDescription(), pilot.getRegistration(),
                managerIds);
    }
}