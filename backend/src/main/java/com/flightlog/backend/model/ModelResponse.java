package com.flightlog.backend.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

@Schema(requiredProperties = {"id", "pilots", "name", "buildDate", "status", "type", "imageUrl",
        "batteryCompatibility", "wingspanMm", "lengthMm", "weightGrams", "manufacturer", "sourceUrl", "notes",
        "flightCount", "totalDurationSeconds"})
public record ModelResponse(Long id, List<ModelPilotResponse> pilots, String name,
        @Schema(types = {"string", "null"}, format = "date") LocalDate buildDate,
        ModelStatus status, ModelType type, String imageUrl,
        @Schema(types = {"object", "null"}) BatteryCompatibilityResponse batteryCompatibility,
        @Schema(types = {"integer", "null"}, format = "int32", minimum = "1", maximum = "2147483647",
                description = "Wingspan in whole millimetres, from 1 through 2147483647, or null when not recorded.")
        Integer wingspanMm,
        @Schema(types = {"integer", "null"}, format = "int32", minimum = "1", maximum = "2147483647",
                description = "Length in whole millimetres, from 1 through 2147483647, or null when not recorded.")
        Integer lengthMm,
        @Schema(types = {"number", "null"}, minimum = "0", exclusiveMinimum = true,
                description = "Empty weight in grams, greater than zero, or null when not recorded; it excludes "
                        + "the battery and uses an empty fuel tank for IC engines.")
        BigDecimal weightGrams,
        @Schema(types = {"string", "null"}, maxLength = ModelMetadata.MANUFACTURER_MAX_LENGTH,
                description = "Trimmed manufacturer or 3D-print designer, or null when not recorded.")
        String manufacturer,
        @Schema(types = {"string", "null"}, format = "uri", maxLength = ModelMetadata.SOURCE_URL_MAX_LENGTH,
                description = "Trimmed source product page URL, or null when not recorded.")
        String sourceUrl,
        @Schema(types = {"string", "null"}, maxLength = ModelMetadata.NOTES_MAX_LENGTH,
                description = "Trimmed free-text notes, or null when not recorded.")
        String notes,
        @Schema(format = "int64", minimum = "0",
                description = "Total number of recorded flights for this model; 0 when none exist.")
        Long flightCount,
        @Schema(format = "int64", minimum = "0",
                description = "Sum of durationSeconds across all recorded flights for this model; 0 when none exist.")
        Long totalDurationSeconds) {
    public static ModelResponse from(AircraftModel model, long flightCount, long totalDurationSeconds) {
        List<ModelPilotResponse> pilots = model.getPilots().stream()
                .map(ModelPilotResponse::from)
                .sorted(Comparator.comparing(ModelPilotResponse::id))
                .toList();
        return new ModelResponse(model.getId(), pilots, model.getName(), model.getBuildDate(),
                model.getStatus(), model.getType(), imageUrl(model.getId()), model.getBatteryCompatibility(),
                model.getWingspanMm(), model.getLengthMm(), model.getWeightGrams(), model.getManufacturer(),
                model.getSourceUrl(), model.getNotes(), flightCount, totalDurationSeconds);
    }

    public static String imageUrl(Long modelId) {
        return "/api/models/" + modelId + "/image";
    }
}
