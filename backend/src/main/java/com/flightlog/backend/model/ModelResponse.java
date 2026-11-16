package com.flightlog.backend.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

@Schema(requiredProperties = {"id", "pilots", "name", "buildDate", "status", "type", "imageUrl",
        "batteryCompatibility"})
public record ModelResponse(Long id, List<ModelPilotResponse> pilots, String name,
        @Schema(types = {"string", "null"}, format = "date") LocalDate buildDate,
        ModelStatus status, ModelType type, String imageUrl,
        @Schema(types = {"object", "null"}) BatteryCompatibilityResponse batteryCompatibility) {
    public static ModelResponse from(AircraftModel model) {
        List<ModelPilotResponse> pilots = model.getPilots().stream()
                .map(ModelPilotResponse::from)
                .sorted(Comparator.comparing(ModelPilotResponse::id))
                .toList();
        return new ModelResponse(model.getId(), pilots, model.getName(), model.getBuildDate(),
                model.getStatus(), model.getType(), imageUrl(model.getId()), model.getBatteryCompatibility());
    }

    public static String imageUrl(Long modelId) {
        return "/api/models/" + modelId + "/image";
    }
}