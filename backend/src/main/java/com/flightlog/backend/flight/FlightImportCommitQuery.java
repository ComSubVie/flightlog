package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;

/** Commit-specific query values added to the common preview scope. */
public class FlightImportCommitQuery extends FlightImportPreviewQuery {
    @Schema(description = "Token returned by the matching preview", requiredMode = Schema.RequiredMode.REQUIRED)
    private String previewToken;
    @Schema(description = "Separate destructive confirmation required for mode=replace", defaultValue = "false")
    private boolean confirmReplace;

    public String getPreviewToken() {
        return previewToken;
    }

    public void setPreviewToken(String previewToken) {
        this.previewToken = previewToken;
    }

    public boolean isConfirmReplace() {
        return confirmReplace;
    }

    public void setConfirmReplace(boolean confirmReplace) {
        this.confirmReplace = confirmReplace;
    }

    @Override
    FlightImportRequest toRequest() {
        FlightImportRequest previewRequest = super.toRequest();
        return new FlightImportRequest(previewRequest.format(), previewRequest.mode(), previewRequest.scope(),
                previewToken, confirmReplace);
    }
}
