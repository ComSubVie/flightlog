package com.flightlog.backend.flight;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.flightlog.backend.common.web.ApiException;
import org.junit.jupiter.api.Test;

class FlightExportLimitsTest {
    @Test
    void fileAndExpandedSizeLimitsAreInclusiveAndRejectTheNextByte() {
        assertBoundary(FlightExportLimits.MAX_FILE_BYTES, "file size");
        assertBoundary(FlightExportLimits.MAX_EXPANDED_BYTES, "expanded workbook");
    }

    @Test
    void zipEntryLimitIsInclusiveAndRejectsAnAdditionalEntry() {
        assertBoundary(FlightExportLimits.MAX_ZIP_ENTRIES, "ZIP entry");
    }

    @Test
    void worksheetRowLimitIncludesItsHeaderAndRejectsAnAdditionalRow() {
        assertBoundary(FlightExportLimits.MAX_WORKSHEET_ROWS, "worksheet row");
    }

    private void assertBoundary(long limit, String description) {
        assertThat(FlightExportLimits.add(limit - 1, 1, limit, description)).isEqualTo(limit);
        assertThatThrownBy(() -> FlightExportLimits.add(limit, 1, limit, description))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining(description);
    }
}
