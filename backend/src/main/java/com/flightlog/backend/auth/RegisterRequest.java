package com.flightlog.backend.auth;

import com.flightlog.backend.common.web.RequestSchemas;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Size(min = 3, max = 64) @Pattern(regexp = "[A-Za-z0-9._-]+") String username,
        @NotBlank @Size(min = 8, max = 100) @Utf8ByteLimit
        @Schema(pattern = RequestSchemas.NONBLANK,
                description = "Password must be 8 to 100 characters and must not exceed 72 UTF-8 bytes.")
        String password,
        @Schema(types = {"string", "null"}) String role) {
}