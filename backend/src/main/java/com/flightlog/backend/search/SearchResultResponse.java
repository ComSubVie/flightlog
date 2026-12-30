package com.flightlog.backend.search;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"id", "label", "context"})
public record SearchResultResponse(
        @Schema(format = "int64", description = "Numeric record identifier for the result link.")
        Long id,
        @Schema(description = "Primary display label for this result.")
        String label,
        @Schema(description = "Secondary display context for this result, or an empty string when none applies.")
        String context) {
}
