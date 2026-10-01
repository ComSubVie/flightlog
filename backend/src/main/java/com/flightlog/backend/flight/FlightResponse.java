package com.flightlog.backend.flight;

import java.time.Instant;
import java.util.List;

public record FlightResponse(Long id, Long pilotId, Long airfieldId, Long modelId, List<Long> batteryIds,
        Instant takeoffAt, Integer durationSeconds, String event) {
    public static FlightResponse from(Flight flight) {
        List<Long> batteryIds = flight.getBatteries().stream().map(battery -> battery.getId()).sorted().toList();
        return new FlightResponse(flight.getId(), flight.getPilot().getId(), flight.getAirfield().getId(),
                flight.getModel().getId(), batteryIds, flight.getTakeoffAt(), flight.getDurationSeconds(),
                flight.getEvent());
    }
}