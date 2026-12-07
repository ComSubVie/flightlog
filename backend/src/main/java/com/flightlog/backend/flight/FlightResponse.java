package com.flightlog.backend.flight;

import com.flightlog.backend.model.ModelResponse;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

@Schema(requiredProperties = {"id", "pilotId", "airfieldId", "modelId", "modelImageUrl", "batteryIds",
        "takeoffAt", "durationSeconds", "takeoffLandingCount", "event", "batteryConnectionMode"})
public record FlightResponse(Long id, Long pilotId,
        @Schema(types = {"integer", "null"}) Long airfieldId, Long modelId, String modelImageUrl,
        List<Long> batteryIds,
        @Schema(description = "Stored takeoff time at microsecond precision.") Instant takeoffAt,
        Integer durationSeconds,
        @Schema(minimum = "1", maximum = "2147483647") Integer takeoffLandingCount,
        @Schema(types = {"string", "null"}) String event,
        @Schema(types = {"string", "null"}) BatteryConnectionMode batteryConnectionMode) {
    public static FlightResponse from(Flight flight, boolean canReadAirfield) {
        List<Long> batteryIds = flight.getBatteries().stream().map(battery -> battery.getId()).sorted().toList();
        Long modelId = flight.getModel().getId();
        return new FlightResponse(flight.getId(), flight.getPilot().getId(),
                canReadAirfield ? flight.getAirfield().getId() : null,
                modelId, ModelResponse.imageUrl(modelId), batteryIds, flight.getTakeoffAt(),
                flight.getDurationSeconds(), flight.getTakeoffLandingCount(), flight.getEvent(),
                flight.getBatteryConnectionMode());
    }
}