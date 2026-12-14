package com.flightlog.backend.auth;

import com.flightlog.backend.common.web.RequestSchemas;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @NotBlank @Schema(minLength = 1, pattern = RequestSchemas.NONBLANK,
                description = "Username matched exactly, or an email address matched without regard to case.")
        String username,
        @NotBlank @Utf8ByteLimit
        @Schema(minLength = 1, pattern = RequestSchemas.NONBLANK,
                description = "Password must not exceed 72 UTF-8 bytes.") String password) {
}