package com.flightlog.backend.airfield;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AirfieldRequest(@NotBlank @Size(max = 120) String name, @NotBlank @Size(max = 240) String location) {
}