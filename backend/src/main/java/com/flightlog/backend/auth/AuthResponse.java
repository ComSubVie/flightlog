package com.flightlog.backend.auth;

import com.flightlog.backend.user.UserRole;

public record AuthResponse(String token, String tokenType, long expiresIn, Long userId, String username,
        UserRole role) {
}