package com.flightlog.backend.user;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"id", "username", "role"})
public record UserResponse(Long id, String username, UserRole role) {
    public static UserResponse from(UserAccount user) {
        return new UserResponse(user.getId(), user.getUsername(), user.getRole());
    }
}