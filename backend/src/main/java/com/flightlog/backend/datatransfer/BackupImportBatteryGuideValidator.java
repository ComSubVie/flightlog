package com.flightlog.backend.datatransfer;

import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.model.BatteryCompatibilityResponse;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

@Component
class BackupImportBatteryGuideValidator {
    private static final String INVALID_BOUNDS = "Versioned battery guide bounds are invalid";

    void validate(BatteryCompatibilityResponse guide) {
        if (guide == null) {
            return;
        }
        require(guide.minCells() == null || guide.minCells() > 0);
        require(guide.maxCells() == null || guide.maxCells() > 0);
        require(guide.minCells() == null || guide.maxCells() == null || guide.minCells() <= guide.maxCells());
        require(validRange(guide.minCapacity(), guide.maxCapacity()));
        require(validRange(guide.minWeightGrams(), guide.maxWeightGrams()));
    }

    private boolean validRange(BigDecimal min, BigDecimal max) {
        return positive(min) && positive(max) && ordered(min, max);
    }

    private boolean positive(BigDecimal value) {
        return value == null || value.signum() > 0;
    }

    private boolean ordered(BigDecimal minimum, BigDecimal maximum) {
        return minimum == null || maximum == null || minimum.compareTo(maximum) <= 0;
    }

    private void require(boolean valid) {
        if (!valid) {
            throw ApiException.badRequest(INVALID_BOUNDS);
        }
    }
}
