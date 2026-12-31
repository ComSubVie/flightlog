package com.flightlog.backend.savedview;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;

@Schema(requiredProperties = {"id", "kind", "name", "filters"})
public record SavedViewResponse(
        @Schema(format = "int64", description = "Numeric identifier of this saved view.")
        Long id,
        @Schema(description = "View type this saved filter set applies to.")
        SavedViewKind kind,
        @Schema(description = "Trimmed saved-view name.")
        String name,
        @Schema(description = "Object mapping view-specific filter keys to trimmed nonblank string values; blank "
                + "values are omitted.")
        Map<String, String> filters) {
}
