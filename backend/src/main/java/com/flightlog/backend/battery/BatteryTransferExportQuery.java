package com.flightlog.backend.battery;

import io.swagger.v3.oas.annotations.media.Schema;

public class BatteryTransferExportQuery {
    @Schema(description = "Export format", requiredMode = Schema.RequiredMode.REQUIRED,
            allowableValues = {"json", "sqlite", "csv", "xlsx"})
    private String format;
    @Schema(description = "Include a leading UTF-8 BOM; supported only for csv", defaultValue = "false")
    private boolean bom;

    public String getFormat() {
        return format;
    }

    public void setFormat(String format) {
        this.format = format;
    }

    public boolean isBom() {
        return bom;
    }

    public void setBom(boolean bom) {
        this.bom = bom;
    }
}
