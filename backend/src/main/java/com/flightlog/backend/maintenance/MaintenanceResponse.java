package com.flightlog.backend.maintenance;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

@Schema(requiredProperties = {"id", "modelId", "date", "testEntry"})
public record MaintenanceResponse(Long id, Long modelId, LocalDate date, Boolean testEntry) {
    public static MaintenanceResponse from(MaintenanceEntry entry) {
        return new MaintenanceResponse(entry.getId(), entry.getModel().getId(), entry.getDate(), entry.getTestEntry());
    }
}