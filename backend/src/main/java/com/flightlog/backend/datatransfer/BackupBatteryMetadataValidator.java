package com.flightlog.backend.datatransfer;

import com.fasterxml.jackson.databind.JsonNode;
import com.flightlog.backend.common.web.ApiException;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

@Component
class BackupBatteryMetadataValidator {
    void validate(BackupDocument document) {
        for (BackupDocument.BatteryRecord battery : document.batteries()) {
            validateRating(battery.chargeCRating());
            validateRating(battery.maxDischargeCRating());
            validateText(battery.manufacturer());
            validateText(battery.batteryType());
        }
    }

    private void validateRating(JsonNode rating) {
        if (rating == null || rating.isNull()) {
            return;
        }
        if (!rating.isNumber() || rating.decimalValue().compareTo(new BigDecimal("0.01")) < 0
                || rating.decimalValue().compareTo(new BigDecimal("999999.99")) > 0
                || rating.decimalValue().scale() > 2) {
            throw ApiException.badRequest("Invalid battery rating");
        }
    }

    private void validateText(JsonNode value) {
        if (value != null && !value.isNull() && !value.isTextual()) {
            throw ApiException.badRequest("Invalid battery metadata");
        }
    }
}
