package com.flightlog.backend.preference;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"theme", "timezone"})
public record UserPreferencesResponse(
        @Schema(description = "Preferred color theme; SYSTEM follows the operating system theme and is the "
                + "default.")
        ThemePreference theme,
        @Schema(description = "Preferred IANA timezone identifier; UTC is the default.")
        String timezone) {
}
