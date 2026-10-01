package com.flightlog.backend.model;

import jakarta.validation.constraints.NotNull;

public record ModelStatusRequest(@NotNull ModelStatus status) {
}