package com.flightlog.backend.maintenance;

import java.time.LocalDate;

public record MaintenanceResponse(Long id, Long modelId, LocalDate date, Boolean testEntry) {
    public static MaintenanceResponse from(MaintenanceEntry entry) {
        return new MaintenanceResponse(entry.getId(), entry.getModel().getId(), entry.getDate(), entry.getTestEntry());
    }
}