package com.flightlog.backend.auth;

import com.flightlog.backend.common.web.RequestSchemas;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @NotBlank @Schema(minLength = 1, pattern = RequestSchemas.NONBLANK) String username,
        @NotBlank @Schema(minLength = 1, pattern = RequestSchemas.NONBLANK) String password) {
}