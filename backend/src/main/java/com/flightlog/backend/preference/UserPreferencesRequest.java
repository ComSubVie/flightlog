package com.flightlog.backend.preference;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(requiredProperties = {"theme", "timezone"})
public record UserPreferencesRequest(@NotNull
        @Schema(description = "Theme preference: LIGHT, DARK, or SYSTEM.")
        ThemePreference theme,
        @Schema(type = "string", minLength = 1, maxLength = UserPreferenceService.TIMEZONE_MAX_LENGTH,
                description = "Trimmed IANA timezone identifier from the Java ZoneId available set, at most 64 "
                        + "characters; blank, unknown, or offset-only values return 400.")
        String timezone) {
}
