package com.flightlog.backend.flight;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Validates the untyped JSON number before fractional or string values can be coerced to integers. */
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = PositiveTakeoffLandingCountValidator.class)
public @interface PositiveTakeoffLandingCount {
    String message() default "must be a positive JSON integer no greater than 2147483647";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
