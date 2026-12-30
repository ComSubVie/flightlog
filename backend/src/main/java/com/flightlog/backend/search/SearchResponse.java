package com.flightlog.backend.search;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(requiredProperties = {"query", "pilots", "models", "airfields", "flights", "batteries"})
public record SearchResponse(
        @Schema(description = "Trimmed search text used for this response.")
        String query,
        @Schema(description = "Up to 10 readable pilot matches ordered by name case-insensitive ascending, then ID "
                + "ascending; empty when none match.")
        List<SearchResultResponse> pilots,
        @Schema(description = "Up to 10 readable model matches ordered by name case-insensitive ascending, then ID "
                + "ascending; empty when none match.")
        List<SearchResultResponse> models,
        @Schema(description = "Up to 10 readable airfield matches ordered by name case-insensitive ascending, then "
                + "ID ascending; empty when none match.")
        List<SearchResultResponse> airfields,
        @Schema(description = "Up to 10 visible flight matches ordered by takeoff time descending, then ID "
                + "ascending; empty when none match. Hidden airfield names never match or appear.")
        List<SearchResultResponse> flights,
        @Schema(description = "Up to 10 readable battery matches ordered by name case-insensitive ascending, then "
                + "ID ascending; empty when none match.")
        List<SearchResultResponse> batteries) {
}
