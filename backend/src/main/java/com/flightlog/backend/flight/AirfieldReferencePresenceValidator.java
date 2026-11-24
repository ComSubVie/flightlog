package com.flightlog.backend.flight;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class AirfieldReferencePresenceValidator
        implements ConstraintValidator<ValidAirfieldReferencePresence, FlightRequest> {
    @Override
    public boolean isValid(FlightRequest request, ConstraintValidatorContext context) {
        if (request == null || request.airfieldIdPresent()) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                .addPropertyNode("airfieldId").addConstraintViolation();
        return false;
    }
}
