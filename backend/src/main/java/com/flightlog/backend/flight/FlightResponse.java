package com.flightlog.backend.flight;

import com.flightlog.backend.model.ModelResponse;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

@Schema(requiredProperties = {"id", "pilotId", "airfieldId", "modelId", "modelImageUrl", "batteryIds",
        "takeoffAt", "durationSeconds", "takeoffLandingCount", "event", "batteryConnectionMode"})
public record FlightResponse(Long id, Long pilotId, Long airfieldId, Long modelId, String modelImageUrl,
        List<Long> batteryIds, Instant takeoffAt, Integer durationSeconds,
        @Schema(minimum = "1", maximum = "2147483647") Integer takeoffLandingCount,
        @Schema(types = {"string", "null"}) String event,
        @Schema(types = {"string", "null"}) BatteryConnectionMode batteryConnectionMode) {
    public static FlightResponse from(Flight flight) {
        List<Long> batteryIds = flight.getBatteries().stream().map(battery -> battery.getId()).sorted().toList();
        Long modelId = flight.getModel().getId();
        return new FlightResponse(flight.getId(), flight.getPilot().getId(), flight.getAirfield().getId(),
                modelId, ModelResponse.imageUrl(modelId), batteryIds, flight.getTakeoffAt(),
                flight.getDurationSeconds(), flight.getTakeoffLandingCount(), flight.getEvent(),
                flight.getBatteryConnectionMode());
    }
}