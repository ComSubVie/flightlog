package com.flightlog.backend.auth;

import com.flightlog.backend.common.web.RequestSchemas;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Size(min = 1, max = 120)
        @Schema(minLength = 1, pattern = RequestSchemas.NONBLANK,
                description = "Display name from 1 to 120 nonblank characters.")
        String name,
        @NotBlank @Size(min = 3, max = 64) @Pattern(regexp = RequestSchemas.USERNAME_PATTERN)
        @Schema(pattern = RequestSchemas.USERNAME_PATTERN,
                description = "Username from 3 to 64 characters using letters, digits, dot, underscore, or hyphen.")
        String username,
        @NotBlank @Size(min = 1, max = 254) @Pattern(regexp = com.flightlog.backend.user.EmailRules.EMAIL_PATTERN)
        @Schema(minLength = 1, maxLength = 254, format = "email",
                pattern = com.flightlog.backend.user.EmailRules.EMAIL_PATTERN,
                description = com.flightlog.backend.user.EmailRules.EMAIL_DESCRIPTION)
        String email,
        @NotBlank @Size(min = 8, max = 100) @Utf8ByteLimit
        @Schema(pattern = RequestSchemas.NONBLANK,
                description = "Password must be 8 to 100 characters and must not exceed 72 UTF-8 bytes.")
        String password,
        @Schema(types = {"string", "null"}) String role) {
}