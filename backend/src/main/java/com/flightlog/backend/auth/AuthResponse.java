package com.flightlog.backend.auth;

import com.flightlog.backend.user.UserRole;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"token", "tokenType", "expiresIn", "userId", "username", "role"})
public record AuthResponse(String token, String tokenType, long expiresIn, Long userId, String username,
        UserRole role) {
}