package com.flightlog.backend.datatransfer;

import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.common.web.ApiException;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
class BackupImportTargetValidator {
    void validate(BackupDocument document, BackupMergeState state) {
        Map<EntityType, Set<String>> live = liveTargets(document, state);
        Map<EntityType, Set<String>> removed = removedTargets(document);
        validateRemoved(live, removed);
        document.comments().forEach(comment -> validateReference(comment.targetType(), comment.targetKey(), live,
                removed));
        document.auditEntries().forEach(audit -> validateReference(audit.targetType(), audit.targetKey(), live,
                removed));
    }

    private Map<EntityType, Set<String>> liveTargets(BackupDocument document, BackupMergeState state) {
        Map<EntityType, Set<String>> live = new EnumMap<>(EntityType.class);
        live.put(EntityType.USER, keys(document.users().stream().map(BackupDocument.UserRecord::key).toList(),
                state.users().keySet()));
        live.put(EntityType.PILOT, keys(document.pilots().stream().map(BackupDocument.PilotRecord::key).toList(),
                state.pilots().keySet()));
        live.put(EntityType.MODEL, keys(document.models().stream().map(BackupDocument.ModelRecord::key).toList(),
                state.models().keySet()));
        live.put(EntityType.AIRFIELD, keys(document.airfields().stream().map(BackupDocument.AirfieldRecord::key).toList(),
                state.airfields().keySet()));
        live.put(EntityType.FLIGHT, keys(document.flights().stream().map(BackupDocument.FlightRecord::key).toList(),
                state.flights().keySet()));
        live.put(EntityType.BATTERY, keys(document.batteries().stream().map(BackupDocument.BatteryRecord::key).toList(),
                state.batteries().keySet()));
        live.put(EntityType.MAINTENANCE, keys(document.maintenanceEntries()
                .stream().map(BackupDocument.MaintenanceRecord::key).toList(), state.maintenance().keySet()));
        return live;
    }

    private Map<EntityType, Set<String>> removedTargets(BackupDocument document) {
        Map<EntityType, Set<String>> removed = new EnumMap<>(EntityType.class);
        document.historicalTargets().forEach(target -> removed.computeIfAbsent(target.type(), unused -> new HashSet<>())
                .add(target.key()));
        return removed;
    }

    private void validateRemoved(Map<EntityType, Set<String>> live, Map<EntityType, Set<String>> removed) {
        removed.forEach((type, keys) -> require(keys.stream().noneMatch(live.getOrDefault(type, Set.of())::contains),
                "A historical target conflicts with a live target identity"));
    }

    private void validateReference(EntityType type, String key, Map<EntityType, Set<String>> live,
            Map<EntityType, Set<String>> removed) {
        require(type != null && key != null && (live.getOrDefault(type, Set.of()).contains(key)
                        || removed.getOrDefault(type, Set.of()).contains(key)),
                "Versioned history refers to an unresolved typed target");
    }

    private Set<String> keys(java.util.Collection<String> incoming, Set<String> stored) {
        Set<String> result = new HashSet<>(stored);
        result.addAll(incoming);
        return result;
    }

    private void require(boolean valid, String message) {
        if (!valid) {
            throw ApiException.badRequest(message);
        }
    }
}
