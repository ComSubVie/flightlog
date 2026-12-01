package com.flightlog.backend.pilot;

import com.flightlog.backend.common.web.RequestSchemas;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PilotRequest(@NotBlank @Size(min = 1, max = 120)
        @Schema(minLength = 1, pattern = RequestSchemas.NONBLANK) String name,
        @Size(max = 2000) @Schema(types = {"string", "null"}) String description,
        @Size(max = 40) @Schema(types = {"string", "null"}) String registration) {
}