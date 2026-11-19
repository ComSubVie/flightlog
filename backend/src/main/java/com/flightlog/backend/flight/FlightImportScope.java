package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;

@Schema(requiredProperties = {"pilotKeys"})
public record FlightImportScope(List<String> pilotKeys, LocalDate fromDate, LocalDate toDate) {
    public FlightImportScope {
        pilotKeys = pilotKeys == null ? List.of() : pilotKeys.stream().distinct().sorted().toList();
    }
}
