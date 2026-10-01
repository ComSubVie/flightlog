package com.flightlog.backend.pilot;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PilotRequest(@NotBlank @Size(max = 120) String name, @Size(max = 2000) String description,
        @Size(max = 40) String registration) {
}