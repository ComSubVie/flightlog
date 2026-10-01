package com.flightlog.backend.user;

import jakarta.validation.constraints.NotNull;

public record RoleChangeRequest(@NotNull UserRole role) {
}