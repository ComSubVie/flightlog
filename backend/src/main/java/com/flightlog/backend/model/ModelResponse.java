package com.flightlog.backend.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

@Schema(requiredProperties = {"id", "pilotId", "name", "buildDate", "status", "type", "imageUrl"})
public record ModelResponse(Long id, Long pilotId, String name,
        @Schema(types = {"string", "null"}, format = "date") LocalDate buildDate,
        ModelStatus status, ModelType type, String imageUrl) {
    public static ModelResponse from(AircraftModel model) {
        return new ModelResponse(model.getId(), model.getPilot().getId(), model.getName(), model.getBuildDate(),
                model.getStatus(), model.getType(), imageUrl(model.getId()));
    }

    public static String imageUrl(Long modelId) {
        return "/api/models/" + modelId + "/image";
    }
}