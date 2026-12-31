package com.flightlog.backend.pilot;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;

@Schema(requiredProperties = {"id", "name", "description", "registration", "managerIds", "imageUrl",
        "flightCount", "totalDurationSeconds", "lastFlightDate"})
public record PilotResponse(Long id, String name, @Schema(types = {"string", "null"}) String description,
        @Schema(types = {"string", "null"}) String registration, List<Long> managerIds, String imageUrl,
        @Schema(format = "int64", minimum = "0",
                description = "Total number of recorded flights for this pilot; 0 when none exist.")
        Long flightCount,
        @Schema(format = "int64", minimum = "0",
                description = "Sum of durationSeconds across all recorded flights for this pilot; 0 when none exist.")
        Long totalDurationSeconds,
        @Schema(types = {"string", "null"}, format = "date",
                description = "Date of the latest recorded flight for this pilot in the caller's preferred timezone, or "
                        + "null when the pilot has no recorded flights.")
        LocalDate lastFlightDate) {
    public static PilotResponse from(Pilot pilot, long flightCount, long totalDurationSeconds,
            LocalDate lastFlightDate) {
        List<Long> managerIds = pilot.getManagers().stream().map(manager -> manager.getId()).sorted().toList();
        return new PilotResponse(pilot.getId(), pilot.getName(), pilot.getDescription(), pilot.getRegistration(),
                managerIds, imageUrl(pilot.getId()), flightCount, totalDurationSeconds, lastFlightDate);
    }

    public static String imageUrl(Long pilotId) {
        return "/api/pilots/" + pilotId + "/image";
    }
}