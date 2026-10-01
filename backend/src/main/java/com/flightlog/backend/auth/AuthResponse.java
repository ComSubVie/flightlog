package com.flightlog.backend.auth;

import com.flightlog.backend.user.UserRole;
import io.swagger.v3.oas.annotations.media.Schema;

public record AuthResponse(String token, String tokenType,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long expiresIn, Long userId, String username,
        UserRole role) {
}