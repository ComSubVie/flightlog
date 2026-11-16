package com.flightlog.backend.model;

import com.flightlog.backend.common.web.RequestSchemas;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record ModelUpdateRequest(
        @NotBlank @Size(min = 1, max = 120) @Schema(minLength = 1, pattern = RequestSchemas.NONBLANK) String name,
        @Schema(types = {"string", "null"}, format = "date") LocalDate buildDate,
        @NotNull ModelStatus status, @NotNull ModelType type,
        @Schema(types = {"object", "null"},
                description = "Omission or null on full update clears the battery compatibility guide.")
        @Valid BatteryCompatibilityRequest batteryCompatibility) {
}
