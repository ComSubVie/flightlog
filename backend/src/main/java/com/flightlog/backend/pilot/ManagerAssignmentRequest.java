package com.flightlog.backend.pilot;

import jakarta.validation.constraints.NotNull;

public record ManagerAssignmentRequest(@NotNull Long userId) {
}