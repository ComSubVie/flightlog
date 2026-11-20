package com.flightlog.backend.flight;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class PositiveTakeoffLandingCountValidator implements ConstraintValidator<PositiveTakeoffLandingCount, Object> {
    @Override
    public boolean isValid(Object value, ConstraintValidatorContext context) {
        return value == null || value instanceof Integer count && count > 0;
    }
}
