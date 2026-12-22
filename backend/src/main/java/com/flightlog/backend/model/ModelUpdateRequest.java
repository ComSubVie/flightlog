package com.flightlog.backend.model;

import com.flightlog.backend.common.web.RequestSchemas;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import tools.jackson.databind.annotation.JsonDeserialize;

public record ModelUpdateRequest(
        @NotBlank @Size(min = 1, max = 120) @Schema(minLength = 1, pattern = RequestSchemas.NONBLANK) String name,
        @Schema(types = {"string", "null"}, format = "date") LocalDate buildDate,
        @NotNull ModelStatus status, @NotNull ModelType type,
        @Schema(types = {"object", "null"},
                description = "Omission or null on full update clears the battery compatibility guide.")
        @Valid BatteryCompatibilityRequest batteryCompatibility,
        @Schema(implementation = Integer.class, types = {"integer", "null"}, format = "int32",
                minimum = "1", maximum = "2147483647",
                description = "Optional wingspan in whole millimetres, from 1 through 2147483647. Omission or null "
                        + "clears the stored value.")
        Object wingspanMm,
        @Schema(implementation = Integer.class, types = {"integer", "null"}, format = "int32",
                minimum = "1", maximum = "2147483647",
                description = "Optional length in whole millimetres, from 1 through 2147483647. Omission or null "
                        + "clears the stored value.")
        Object lengthMm,
        @DecimalMin(value = "0", inclusive = false)
        @JsonDeserialize(using = ModelMetadata.StrictDecimalDeserializer.class)
        @Schema(types = {"number", "null"}, minimum = "0", exclusiveMinimum = true,
                description = "Optional empty weight in grams, greater than zero; it excludes the battery and uses "
                        + "an empty fuel tank for IC engines. Omission or null clears the stored value; decimals "
                        + "are preserved exactly.")
        BigDecimal weightGrams,
        @Schema(types = {"string", "null"}, maxLength = ModelMetadata.MANUFACTURER_MAX_LENGTH,
                description = "Optional manufacturer or 3D-print designer, trimmed to at most 120 characters; "
                        + "blank, null, or omission clears the stored value.")
        String manufacturer,
        @Schema(types = {"string", "null"}, format = "uri", maxLength = ModelMetadata.SOURCE_URL_MAX_LENGTH,
                description = "Optional source product page URL, trimmed to at most 2048 characters. It must be an "
                        + "absolute HTTP(S) URL with a domain-name host and no credentials; IPv4 and IPv6 hosts "
                        + "are rejected. Blank, null, or omission clears the stored value.")
        String sourceUrl,
        @Schema(types = {"string", "null"}, maxLength = ModelMetadata.NOTES_MAX_LENGTH,
                description = "Optional free-text notes, trimmed to at most 2000 characters; blank, null, or "
                        + "omission clears the stored value.")
        String notes) {
}
