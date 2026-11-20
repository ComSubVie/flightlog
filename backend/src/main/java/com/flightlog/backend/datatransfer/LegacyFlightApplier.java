package com.flightlog.backend.datatransfer;

import com.flightlog.backend.audit.AuditService;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.dev.DevSeedData;
import com.flightlog.backend.flight.Flight;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class LegacyFlightApplier {
    private final LegacyMergeRepositories repositories;
    private final AuditService auditService;

    public LegacyFlightApplier(LegacyMergeRepositories repositories, AuditService auditService) {
        this.repositories = repositories;
        this.auditService = auditService;
    }

    public void apply(DevSeedData data, LegacyMergeRows rows, LegacyMergePlan plan) {
        var changes = plan.collections().get("flights");
        for (DevSeedData.Flight item : data.flights()) {
            if (!changes.changed(item.key())) {
                continue;
            }
            boolean create = changes.createKey(item.key());
            Flight flight = rows.flights().get(item.key());
            DevSeedData.FlightReferences references = item.references();
            DevSeedData.FlightDetails details = item.details();
            var pilot = rows.pilots().get(references.pilotKey());
            var airfield = rows.airfields().get(references.airfieldKey());
            var model = rows.models().get(references.modelKey());
            Set<Battery> linkedBatteries = references.batteryKeys().stream()
                    .map(rows.batteries()::get).collect(Collectors.toSet());
            if (create) {
                flight = new Flight(pilot, airfield, model, linkedBatteries);
                flight.setTransferKey(item.key());
            } else {
                flight.updateResources(pilot, airfield, model, linkedBatteries);
            }
            var mode = create ? null : flight.getBatteryConnectionMode();
            flight.setFlightDetails(details.takeoffAt(), details.durationSeconds(), details.takeoffLandingCount(),
                    details.event(), mode);
            flight = repositories.flights().saveAndFlush(flight);
            rows.flights().put(item.key(), flight);
            audit(flight, create);
        }
    }

    private void audit(Flight flight, boolean create) {
        auditService.record(EntityType.FLIGHT, flight.getId(),
                create ? "LEGACY_MERGE_CREATED" : "LEGACY_MERGE_UPDATED",
                create ? "Legacy seed record created" : "Legacy seed record updated");
    }
}
