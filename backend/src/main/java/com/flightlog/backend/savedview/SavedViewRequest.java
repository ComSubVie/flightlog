package com.flightlog.backend.savedview;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.util.Map;
import tools.jackson.databind.JsonNode;

@Schema(requiredProperties = {"kind", "name", "filters"})
public record SavedViewRequest(@NotNull
        @Schema(description = "View type this saved filter set applies to.")
        SavedViewKind kind,
        @NotNull
        @Schema(type = "string", minLength = 1, maxLength = SavedViewFilters.NAME_MAX_LENGTH,
                description = "Trimmed saved-view name.")
        String name,
        @NotNull
        @Schema(implementation = Map.class, types = {"object"},
                additionalProperties = Schema.AdditionalPropertiesValue.USE_ADDITIONAL_PROPERTIES_ANNOTATION,
                additionalPropertiesSchema = String.class,
                description = "Object mapping allowed view-specific filter keys to string values; keys must be "
                        + "supported by the selected kind, values are trimmed and blank values are omitted, and "
                        + "unknown keys or non-string values return 400.")
        JsonNode filters) {
}
