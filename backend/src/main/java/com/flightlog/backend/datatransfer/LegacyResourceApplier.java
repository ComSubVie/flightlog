package com.flightlog.backend.datatransfer;

import com.flightlog.backend.audit.AuditService;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.dev.DevSeedData;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.pilot.Pilot;
import org.springframework.stereotype.Component;

@Component
public class LegacyResourceApplier {
    private final LegacyMergeRepositories repositories;
    private final AuditService auditService;

    public LegacyResourceApplier(LegacyMergeRepositories repositories, AuditService auditService) {
        this.repositories = repositories;
        this.auditService = auditService;
    }

    public void apply(DevSeedData data, LegacyMergeRows rows, LegacyMergePlan plan) {
        applyModels(data, rows, plan.collections().get("models"));
        applyBatteries(data, rows, plan.collections().get("batteries"));
        applyAirfields(data, rows, plan.collections().get("airfields"));
    }

    private void applyModels(DevSeedData data, LegacyMergeRows rows,
            LegacyMergePlan.CollectionChanges changes) {
        for (DevSeedData.Model item : data.models()) {
            if (!changes.changed(item.key())) {
                continue;
            }
            boolean create = changes.createKey(item.key());
            var associatedPilots = item.pilotKeys().stream().map(rows.pilots()::get).toList();
            AircraftModel model = rows.models().get(item.key());
            if (create) {
                model = new AircraftModel(associatedPilots.getFirst(), item.name(), item.buildDate(),
                        item.status(), item.type());
                model.setTransferKey(item.key());
            } else {
                model.updateLegacyFields(item.name(), item.buildDate(), item.status(), item.type());
            }
            model.replacePilots(associatedPilots);
            model = repositories.models().saveAndFlush(model);
            rows.models().put(item.key(), model);
            audit(EntityType.MODEL, model.getId(), create);
        }
    }

    private void applyBatteries(DevSeedData data, LegacyMergeRows rows,
            LegacyMergePlan.CollectionChanges changes) {
        for (DevSeedData.Battery item : data.batteries()) {
            if (!changes.changed(item.key())) {
                continue;
            }
            boolean create = changes.createKey(item.key());
            Battery battery = rows.batteries().get(item.key());
            Pilot owner = rows.pilots().get(item.pilotKey());
            if (create) {
                battery = new Battery(owner, item.name(), item.cellCount(), item.capacity(), item.cRating());
                battery.setTransferKey(item.key());
            }
            battery.updateLegacyFields(owner, new Battery.LegacyValues(item.name(), item.cellCount(),
                    item.capacity(), item.cRating(), item.cycles(), item.purchaseDate(), item.status()));
            battery = repositories.batteries().saveAndFlush(battery);
            rows.batteries().put(item.key(), battery);
            audit(EntityType.BATTERY, battery.getId(), create);
        }
    }

    private void applyAirfields(DevSeedData data, LegacyMergeRows rows,
            LegacyMergePlan.CollectionChanges changes) {
        for (DevSeedData.Airfield item : data.airfields()) {
            if (!changes.changed(item.key())) {
                continue;
            }
            boolean create = changes.createKey(item.key());
            var airfield = rows.airfields().get(item.key());
            if (create) {
                airfield = new com.flightlog.backend.airfield.Airfield(item.name(), item.latitude(), item.longitude());
                airfield.setTransferKey(item.key());
            } else {
                airfield.update(item.name(), item.latitude(), item.longitude());
            }
            airfield = repositories.airfields().saveAndFlush(airfield);
            rows.airfields().put(item.key(), airfield);
            audit(EntityType.AIRFIELD, airfield.getId(), create);
        }
    }

    private void audit(EntityType type, Long id, boolean create) {
        auditService.record(type, id, create ? "LEGACY_MERGE_CREATED" : "LEGACY_MERGE_UPDATED",
                create ? "Legacy seed record created" : "Legacy seed record updated");
    }
}
