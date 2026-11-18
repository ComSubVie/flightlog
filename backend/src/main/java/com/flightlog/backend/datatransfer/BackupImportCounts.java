package com.flightlog.backend.datatransfer;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Component;

@Component
class BackupImportCounts {
    Map<String, LegacyMergeCounts> calculate(BackupDocument incoming, BackupDocument current) {
        Map<String, LegacyMergeCounts> result = new LinkedHashMap<>();
        result.put("users", count(incoming.users(), current.users(), BackupDocument.UserRecord::key));
        result.put("pilots", count(incoming.pilots(), current.pilots(), BackupDocument.PilotRecord::key));
        result.put("models", count(incoming.models(), current.models(), BackupDocument.ModelRecord::key));
        result.put("batteries", count(incoming.batteries(), current.batteries(), BackupDocument.BatteryRecord::key));
        result.put("airfields", count(incoming.airfields(), current.airfields(), BackupDocument.AirfieldRecord::key));
        result.put("flights", count(incoming.flights(), current.flights(), BackupDocument.FlightRecord::key));
        result.put("charges", count(incoming.charges(), current.charges(), BackupDocument.ChargeRecord::key));
        result.put("maintenanceEntries", count(incoming.maintenanceEntries(), current.maintenanceEntries(),
                BackupDocument.MaintenanceRecord::key));
        result.put("modelImages", count(incoming.modelImages(), current.modelImages(),
                BackupDocument.ModelImageRecord::key));
        result.put("comments", count(incoming.comments(), current.comments(), BackupDocument.CommentRecord::key));
        result.put("auditEntries", count(incoming.auditEntries(), current.auditEntries(),
                BackupDocument.AuditRecord::key));
        result.put("historicalTargets", count(incoming.historicalTargets(), current.historicalTargets(),
                target -> target.type().name() + ":" + target.key()));
        return result;
    }

    private <T> LegacyMergeCounts count(List<T> incoming, List<T> current, Function<T, String> key) {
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
        return new LegacyMergeCounts(create, update, noOp);
    }
}
