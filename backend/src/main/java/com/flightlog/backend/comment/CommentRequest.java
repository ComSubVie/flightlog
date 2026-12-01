package com.flightlog.backend.comment;

import com.flightlog.backend.common.web.RequestSchemas;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CommentRequest(@NotBlank @Size(min = 1, max = 2000)
        @Schema(minLength = 1, pattern = RequestSchemas.NONBLANK) String text) {
}