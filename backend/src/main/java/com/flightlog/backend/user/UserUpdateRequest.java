package com.flightlog.backend.user;

import com.flightlog.backend.common.web.RequestSchemas;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UserUpdateRequest(
        @NotBlank @Size(min = 1, max = 120)
        @Schema(minLength = 1, pattern = RequestSchemas.NONBLANK,
                description = "Display name from 1 to 120 nonblank characters.")
        String name,
        @NotBlank @Size(min = 3, max = 64) @Pattern(regexp = RequestSchemas.USERNAME_PATTERN)
        @Schema(pattern = RequestSchemas.USERNAME_PATTERN,
                description = "Username from 3 to 64 characters using letters, digits, dot, underscore, or hyphen.")
        String username,
        @Size(min = 1, max = 254) @Pattern(regexp = com.flightlog.backend.user.EmailRules.EMAIL_PATTERN)
        @Schema(types = {"string", "null"}, maxLength = 254, format = "email",
                pattern = com.flightlog.backend.user.EmailRules.EMAIL_PATTERN,
                description = "Nullable email address used as an alternative case-insensitive login identifier. "
                        + "Null clears the address.")
        String email,
        @NotNull UserRole role,
        @Schema(types = {"string"},
                description = "Optional new password. A blank or absent value leaves the existing password "
                        + "unchanged; a supplied value must be 8 to 100 characters and at most 72 UTF-8 bytes.")
        String password) {
}
