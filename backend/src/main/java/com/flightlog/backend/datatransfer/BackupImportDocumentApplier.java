package com.flightlog.backend.datatransfer;

import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.battery.BatteryHealthRecalculator;
import com.flightlog.backend.battery.Charge;
import com.flightlog.backend.user.UserAccount;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
class BackupImportDocumentApplier {
    private final BackupImportPeopleApplier peopleApplier;
    private final BackupImportResourceApplier resourceApplier;
    private final BackupImportFlightApplier flightApplier;
    private final BackupImportHistoryApplier historyApplier;
    private final BackupImportLocalAuditWriter auditWriter;

    BackupImportDocumentApplier(BackupImportPeopleApplier peopleApplier,
            BackupImportResourceApplier resourceApplier, BackupImportFlightApplier flightApplier,
            BackupImportHistoryApplier historyApplier, BackupImportLocalAuditWriter auditWriter) {
        this.peopleApplier = peopleApplier;
        this.resourceApplier = resourceApplier;
        this.flightApplier = flightApplier;
        this.historyApplier = historyApplier;
        this.auditWriter = auditWriter;
    }

    boolean apply(BackupDocument document, BackupMergeState current, UserAccount actor, boolean replacing) {
        BackupMergeApplyState state = new BackupMergeApplyState(current);
        boolean peopleChanged = peopleApplier.apply(document, state, current.document(), replacing);
        boolean resourcesChanged = resourceApplier.apply(document, state, current.document(), replacing);
        boolean flightsChanged = flightApplier.apply(document, state, current.document());
        boolean historyChanged = historyApplier.apply(document, state, current.document());
        boolean changed = peopleChanged || resourcesChanged || flightsChanged || historyChanged;
        if (changed && !replacing) {
            auditWriter.record(state.users().get(actor.getTransferKey()));
        }
        recalculateBatteries(document, current.document(), replacing, state);
        return changed;
    }

    private void recalculateBatteries(BackupDocument document, BackupDocument current, boolean replacing,
            BackupMergeApplyState state) {
        Map<Long, Battery> affected = affectedBatteries(document, current, replacing, state);
        if (affected.isEmpty()) {
            return;
        }
        Map<Long, List<Charge>> chargesByBattery = new HashMap<>();
        for (Charge charge : state.charges().values()) {
            if (affected.containsKey(charge.getBatteryId())) {
                chargesByBattery.computeIfAbsent(charge.getBatteryId(), id -> new ArrayList<>()).add(charge);
            }
        }
        for (Battery battery : affected.values()) {
            BatteryHealthRecalculator.recalculateLoaded(battery,
                    chargesByBattery.getOrDefault(battery.getId(), List.of()));
        }
    }

    private Map<Long, Battery> affectedBatteries(BackupDocument document, BackupDocument current,
            boolean replacing, BackupMergeApplyState state) {
        Map<Long, Battery> affected = new HashMap<>();
        Map<String, BackupDocument.BatteryRecord> oldBatteries = replacing
                ? Map.of() : recordsByKey(current.batteries(), BackupDocument.BatteryRecord::key);
        for (BackupDocument.BatteryRecord record : document.batteries()) {
            if (batteryChanged(record, oldBatteries)) {
                collectAffected(state, record.key(), affected);
            }
        }
        Map<String, BackupDocument.ChargeRecord> oldCharges = replacing
                ? Map.of() : recordsByKey(current.charges(), BackupDocument.ChargeRecord::key);
        for (BackupDocument.ChargeRecord record : document.charges()) {
            chargeAffected(state, record, oldCharges, affected);
        }
        return affected;
    }

    private boolean batteryChanged(BackupDocument.BatteryRecord record,
            Map<String, BackupDocument.BatteryRecord> oldBatteries) {
        BackupDocument.BatteryRecord previous = oldBatteries.get(record.key());
        return !BackupBatteryApplier.effectiveBattery(record, previous).equals(previous);
    }

    private void chargeAffected(BackupMergeApplyState state, BackupDocument.ChargeRecord record,
            Map<String, BackupDocument.ChargeRecord> oldCharges, Map<Long, Battery> affected) {
        BackupDocument.ChargeRecord previous = oldCharges.get(record.key());
        if (record.equals(previous)) {
            return;
        }
        collectAffected(state, record.batteryKey(), affected);
        if (previous != null) {
            collectAffected(state, previous.batteryKey(), affected);
        }
    }

    private <T> Map<String, T> recordsByKey(List<T> records,
            java.util.function.Function<T, String> key) {
        Map<String, T> result = new HashMap<>();
        for (T record : records) {
            result.put(key.apply(record), record);
        }
        return result;
    }

    private void collectAffected(BackupMergeApplyState state, String key, Map<Long, Battery> affected) {
        Battery battery = state.batteries().get(key);
        if (battery != null && battery.getId() != null) {
            affected.put(battery.getId(), battery);
        }
    }
}
