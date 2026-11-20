package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Set;

public record FlightRequest(@NotNull Long pilotId, @NotNull Long airfieldId, @NotNull Long modelId,
        @NotNull @Schema(description = "Battery IDs; an empty array is allowed.") Set<@NotNull Long> batteryIds,
        @NotNull Instant takeoffAt,
        @NotNull @Positive @Schema(minimum = "1") Integer durationSeconds,
        @PositiveTakeoffLandingCount
        @Schema(types = {"integer", "null"}, minimum = "1", maximum = "2147483647", defaultValue = "1")
        Object takeoffLandingCount,
        @Size(max = 2000) @Schema(types = {"string", "null"}) String event,
        @Schema(types = {"string", "null"},
                description = "SERIES or PARALLEL. Omission or null preserves legacy unspecified mode, including "
                        + "multi-battery requests; compatibility and parallel-layout mismatches are advisory.")
        BatteryConnectionMode batteryConnectionMode) {
    public Integer normalizedTakeoffLandingCount() {
        return takeoffLandingCount == null ? 1 : (Integer) takeoffLandingCount;
    }
}