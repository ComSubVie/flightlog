package com.flightlog.backend.model;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record ModelRequest(@NotNull Long pilotId, @NotBlank @Size(max = 120) String name, LocalDate buildDate,
        @NotNull ModelStatus status, @NotNull ModelType type) {
}