package com.flightlog.backend.comment;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Parameter(description = "Supported entity name (case-insensitive)",
        schema = @Schema(allowableValues = {"pilots", "models", "airfields", "flights", "batteries", "maintenance"}))
public @interface EngagementTarget {
}
