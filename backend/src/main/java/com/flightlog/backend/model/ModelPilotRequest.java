package com.flightlog.backend.model;

import jakarta.validation.constraints.NotNull;

public record ModelPilotRequest(@NotNull Long pilotId) {
}
