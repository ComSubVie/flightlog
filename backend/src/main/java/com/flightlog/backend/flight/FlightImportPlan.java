package com.flightlog.backend.flight;

import java.util.List;

record FlightImportPlan(List<FlightImportPlanner.PlannedFlight> rows, List<Flight> removed) {
    FlightImportPlan {
        rows = List.copyOf(rows);
        removed = List.copyOf(removed);
    }
}
