package com.flightlog.backend.model;

import java.time.LocalDate;

public record ModelResponse(Long id, Long pilotId, String name, LocalDate buildDate, ModelStatus status) {
    public static ModelResponse from(AircraftModel model) {
        return new ModelResponse(model.getId(), model.getPilot().getId(), model.getName(), model.getBuildDate(),
                model.getStatus());
    }
}