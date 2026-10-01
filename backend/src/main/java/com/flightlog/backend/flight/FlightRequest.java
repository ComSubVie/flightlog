package com.flightlog.backend.flight;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Set;

public record FlightRequest(@NotNull Long pilotId, @NotNull Long airfieldId, @NotNull Long modelId,
        @NotEmpty Set<@NotNull Long> batteryIds, @NotNull Instant takeoffAt, @NotNull @Positive Integer durationSeconds,
        @Size(max = 2000) String event) {
}