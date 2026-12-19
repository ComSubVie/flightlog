package com.flightlog.backend.battery;

import com.flightlog.backend.audit.AuditService;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.pilot.Pilot;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record BatteryImportRequest(String format, List<Long> defaultPilotIds,
        Map<String, List<Long>> assignments, String previewToken) {
    static void apply(BatteryImportPlan plan, BatteryRepository batteryRepository,
            ChargeRepository chargeRepository, AuditService auditService) {
        Map<String, Battery> batteries = new LinkedHashMap<>();
        for (BatteryImportPlan.PlannedBattery item : plan.batteries()) {
            batteries.put(item.incoming().key(), applyBattery(item, batteryRepository, auditService));
        }
        for (BatteryImportPlan.PlannedCharge item : plan.charges()) {
            applyCharge(item, batteries.get(item.incoming().batteryKey()), chargeRepository, auditService);
        }
    }

    private static Battery applyBattery(BatteryImportPlan.PlannedBattery item,
            BatteryRepository batteryRepository, AuditService auditService) {
        if (item.existing() == null) {
            return createBattery(item, batteryRepository, auditService);
        }
        if (item.noOp()) {
            return item.existing();
        }
        return updateBattery(item, batteryRepository, auditService);
    }

    private static Battery createBattery(BatteryImportPlan.PlannedBattery item,
            BatteryRepository batteryRepository, AuditService auditService) {
        BatteryTransferDocument.BatteryRecord data = item.incoming();
        Battery battery = new Battery(item.selectedPilots().getFirst(), data.name(), data.cellCount(),
                data.capacity(), data.cRating());
        battery.setTransferKey(data.key());
        applyFields(battery, data);
        addPilots(battery, item.selectedPilots());
        Battery saved = batteryRepository.saveAndFlush(battery);
        auditService.record(EntityType.BATTERY, saved.getId(), "BATTERY_CREATED", "Battery imported");
        return saved;
    }

    private static Battery updateBattery(BatteryImportPlan.PlannedBattery item,
            BatteryRepository batteryRepository, AuditService auditService) {
        Battery battery = item.existing();
        applyFields(battery, item.incoming());
        addPilots(battery, item.selectedPilots());
        Battery saved = batteryRepository.saveAndFlush(battery);
        auditService.record(EntityType.BATTERY, saved.getId(), "BATTERY_UPDATED", "Battery imported");
        return saved;
    }

    private static void applyFields(Battery battery, BatteryTransferDocument.BatteryRecord data) {
        battery.update(data.name(), data.cellCount(), data.capacity(), data.cRating());
        battery.setMetadata(BatteryImportPreviewQuery.normalizeText(data.manufacturer()),
                BatteryImportPreviewQuery.normalizeText(data.batteryType()), data.chargeCRating(),
                data.maxDischargeCRating());
        battery.setWeightGrams(data.weightGrams());
        battery.setCycles(data.cycles());
        battery.setPurchaseDate(data.purchaseDate());
        battery.setStatus(BatteryStatus.valueOf(data.status()));
    }

    private static void addPilots(Battery battery, List<Pilot> pilots) {
        for (Pilot pilot : pilots) {
            if (!battery.hasPilot(pilot.getId())) {
                battery.addPilot(pilot);
            }
        }
    }

    private static void applyCharge(BatteryImportPlan.PlannedCharge item, Battery target,
            ChargeRepository chargeRepository, AuditService auditService) {
        Charge existing = item.existing();
        if (existing == null) {
            createCharge(item, target, chargeRepository, auditService);
        } else if (!item.noOp()) {
            updateCharge(existing, item, target, chargeRepository, auditService);
        }
    }

    private static void createCharge(BatteryImportPlan.PlannedCharge item, Battery target,
            ChargeRepository chargeRepository, AuditService auditService) {
        BatteryTransferDocument.ChargeRecord data = item.incoming();
        Charge charge = new Charge(target.getId(), data.chargedAt(), data.capacityCharged(),
                data.cellVoltages(), data.cellResistances());
        charge.setTransferKey(data.key());
        chargeRepository.saveAndFlush(charge);
        auditService.record(EntityType.BATTERY, target.getId(), "CHARGE_CREATED", "Battery charge imported");
    }

    private static void updateCharge(Charge existing, BatteryImportPlan.PlannedCharge item, Battery target,
            ChargeRepository chargeRepository, AuditService auditService) {
        BatteryTransferDocument.ChargeRecord data = item.incoming();
        existing.restoreBackupFields(target.getId(), data.chargedAt(), data.capacityCharged(),
                data.cellVoltages(), data.cellResistances());
        chargeRepository.saveAndFlush(existing);
        auditService.record(EntityType.BATTERY, target.getId(), "CHARGE_UPDATED", "Battery charge imported");
    }
}
