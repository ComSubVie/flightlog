package com.flightlog.backend.model;

import com.flightlog.backend.common.web.RequestSchemas;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record ModelRequest(@NotNull Long pilotId,
        @NotBlank @Size(min = 1, max = 120) @Schema(minLength = 1, pattern = RequestSchemas.NONBLANK) String name,
        @Schema(types = {"string", "null"}, format = "date") LocalDate buildDate,
        @NotNull ModelStatus status, @NotNull ModelType type,
        @Schema(types = {"object", "null"},
                description = "Optional inclusive combination guide; null or no bounds means no guide.")
        @Valid BatteryCompatibilityRequest batteryCompatibility) {
}