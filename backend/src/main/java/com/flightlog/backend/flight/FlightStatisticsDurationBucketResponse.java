package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"label", "minimumSeconds", "maximumSeconds", "flights"})
public record FlightStatisticsDurationBucketResponse(
        @Schema(description = "Human-readable duration bucket label.")
        String label,
        @Schema(format = "int64", minimum = "0",
                description = "Inclusive lower duration bound in seconds for this bucket.")
        Long minimumSeconds,
        @Schema(types = {"integer", "null"}, format = "int64", minimum = "0",
                description = "Exclusive upper bound in seconds; null only for the final open-ended bucket.")
        Long maximumSeconds,
        @Schema(format = "int64", minimum = "0",
                description = "Number of matching flights with durationSeconds in this bucket; 0 when none fall "
                        + "in the bucket.")
        Long flights) {
}
