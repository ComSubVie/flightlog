package com.flightlog.backend.auth;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class Utf8ByteLimitValidator implements ConstraintValidator<Utf8ByteLimit, String> {
    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        return value == null || PasswordLimits.isWithinUtf8ByteLimit(value);
    }
}
