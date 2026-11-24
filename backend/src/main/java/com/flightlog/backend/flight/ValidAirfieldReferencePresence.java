package com.flightlog.backend.flight;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Constraint(validatedBy = AirfieldReferencePresenceValidator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidAirfieldReferencePresence {
    String message() default "airfieldId is required";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
