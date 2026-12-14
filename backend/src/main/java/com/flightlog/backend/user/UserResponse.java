package com.flightlog.backend.user;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"id", "username", "name", "role", "email"})
public record UserResponse(Long id, String username, String name, @Schema(types = {"string", "null"}) String email,
        UserRole role) {
    public static UserResponse from(UserAccount user) {
        return new UserResponse(user.getId(), user.getUsername(), user.getName(), user.getEmail(), user.getRole());
    }
}