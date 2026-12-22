package com.flightlog.backend.datatransfer;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Component;

@Component
class BackupImportCounts {
    Map<String, BackupReplaceCounts> replacement(BackupDocument incoming, BackupDocument current) {
        Map<String, BackupReplaceCounts> result = new LinkedHashMap<>();
        result.put("users", replacementCount(incoming.users(), current.users()));
        result.put("pilots", replacementCount(incoming.pilots(), current.pilots()));
        result.put("models", replacementCount(incoming.models(), current.models()));
        result.put("batteries", replacementCount(incoming.batteries(), current.batteries()));
        result.put("airfields", replacementCount(incoming.airfields(), current.airfields()));
        result.put("flights", replacementCount(incoming.flights(), current.flights()));
        result.put("charges", replacementCount(incoming.charges(), current.charges()));
        result.put("maintenanceEntries", replacementCount(incoming.maintenanceEntries(), current.maintenanceEntries()));
        result.put("modelImages", replacementCount(incoming.modelImages(), current.modelImages()));
        result.put("pilotImages", replacementCount(incoming.pilotImages(), current.pilotImages()));
        result.put("comments", replacementCount(incoming.comments(), current.comments()));
        result.put("auditEntries", replacementCount(incoming.auditEntries(), current.auditEntries()));
        result.put("historicalTargets", replacementCount(incoming.historicalTargets(), current.historicalTargets()));
        return result;
    }

    Map<String, BackupMergeCounts> calculate(BackupDocument incoming, BackupDocument current) {
        Map<String, BackupMergeCounts> result = new LinkedHashMap<>();
        result.put("users", count(incoming.users(), current.users(), BackupDocument.UserRecord::key));
        result.put("pilots", count(incoming.pilots(), current.pilots(), BackupDocument.PilotRecord::key));
        Map<String, BackupDocument.ModelRecord> oldModels = new HashMap<>();
        current.models().forEach(model -> oldModels.put(model.key(), model));
        result.put("models", count(incoming.models().stream()
                .map(model -> BackupImportResourceApplier.effectiveModel(model, oldModels.get(model.key())))
                .toList(), current.models(), BackupDocument.ModelRecord::key));
        Map<String, BackupDocument.BatteryRecord> oldBatteries = new HashMap<>();
        current.batteries().forEach(battery -> oldBatteries.put(battery.key(), battery));
        result.put("batteries", count(incoming.batteries().stream()
                .map(battery -> BackupBatteryApplier.effectiveBattery(battery, oldBatteries.get(battery.key())))
                .toList(), current.batteries(), BackupDocument.BatteryRecord::key));
        Map<String, BackupDocument.AirfieldRecord> oldAirfields = new HashMap<>();
        current.airfields().forEach(airfield -> oldAirfields.put(airfield.key(), airfield));
        result.put("airfields", count(incoming.airfields().stream()
                .map(airfield -> BackupImportResourceApplier.effectiveAirfield(
                        airfield, oldAirfields.get(airfield.key())))
                .toList(), current.airfields(), BackupDocument.AirfieldRecord::key));
        result.put("flights", count(incoming.flights(), current.flights(), BackupDocument.FlightRecord::key));
        result.put("charges", count(incoming.charges(), current.charges(), BackupDocument.ChargeRecord::key));
        result.put("maintenanceEntries", count(incoming.maintenanceEntries(), current.maintenanceEntries(),
                BackupDocument.MaintenanceRecord::key));
        result.put("modelImages", count(incoming.modelImages(), current.modelImages(),
                BackupDocument.ModelImageRecord::key));
        result.put("pilotImages", count(incoming.pilotImages(), current.pilotImages(),
                BackupDocument.PilotImageRecord::key));
        result.put("comments", count(incoming.comments(), current.comments(), BackupDocument.CommentRecord::key));
        result.put("auditEntries", count(incoming.auditEntries(), current.auditEntries(),
                BackupDocument.AuditRecord::key));
        result.put("historicalTargets", count(incoming.historicalTargets(), current.historicalTargets(),
                target -> target.type().name() + ":" + target.key()));
        return result;
    }

    private <T> BackupMergeCounts count(List<T> incoming, List<T> current, Function<T, String> key) {
        Map<String, T> existing = new HashMap<>();
        current.forEach(record -> existing.put(key.apply(record), record));
        int create = 0;
        int update = 0;
        int noOp = 0;
        for (T record : incoming) {
            T stored = existing.get(key.apply(record));
            if (stored == null) {
                create++;
            } else if (record.equals(stored)) {
                noOp++;
            } else {
                update++;
            }
        }
        return new BackupMergeCounts(create, update, noOp);
    }

    private BackupReplaceCounts replacementCount(List<?> incoming, List<?> current) {
        return new BackupReplaceCounts(current.size(), incoming.size());
    }
}
