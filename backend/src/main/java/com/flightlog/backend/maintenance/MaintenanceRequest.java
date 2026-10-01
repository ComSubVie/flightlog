package com.flightlog.backend.maintenance;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record MaintenanceRequest(@NotNull LocalDate date, @NotNull Boolean testEntry) {
}