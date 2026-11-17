package com.flightlog.backend.datatransfer;

import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.common.persistence.BaseEntity;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class BackupReferenceIndex {
    private static final Comparator<String> KEY_ORDER = Comparator.naturalOrder();

    private final Map<EntityType, Map<Long, String>> keys;

    private BackupReferenceIndex(Map<EntityType, Map<Long, String>> keys) {
        this.keys = keys;
    }

    static BackupReferenceIndex from(BackupSnapshot snapshot) {
        Map<EntityType, Map<Long, String>> keys = new EnumMap<>(EntityType.class);
        keys.put(EntityType.USER, keysById(snapshot.users()));
        keys.put(EntityType.PILOT, keysById(snapshot.pilots()));
        keys.put(EntityType.MODEL, keysById(snapshot.models()));
        keys.put(EntityType.BATTERY, keysById(snapshot.batteries()));
        keys.put(EntityType.AIRFIELD, keysById(snapshot.airfields()));
        keys.put(EntityType.FLIGHT, keysById(snapshot.flights()));
        keys.put(EntityType.MAINTENANCE, keysById(snapshot.maintenanceEntries()));
        return new BackupReferenceIndex(Map.copyOf(keys));
    }

    String key(BaseEntity record) {
        if (record.getId() == null || record.getTransferKey() == null || record.getTransferKey().isBlank()) {
            throw new IllegalStateException("A record without a stable identity prevents a complete backup.");
        }
        return record.getTransferKey();
    }

    String keyFor(EntityType type, Long id) {
        Map<Long, String> typedKeys = type == null ? null : keys.get(type);
        if (typedKeys == null || !typedKeys.containsKey(id)) {
            throw new IllegalStateException("A retained history or association has no resolvable typed target.");
        }
        return typedKeys.get(id);
    }

    <T extends BaseEntity> List<String> sortedKeys(Collection<T> records, EntityType type) {
        return records.stream().map(record -> keyFor(type, record.getId())).sorted(KEY_ORDER).toList();
    }

    private static <T extends BaseEntity> Map<Long, String> keysById(Collection<T> records) {
        Map<Long, String> result = new HashMap<>();
        Set<String> seen = new HashSet<>();
        for (T record : records) {
            String transferKey = requireStableKey(record);
            if (!seen.add(transferKey)) {
                throw new IllegalStateException("A duplicate stable record identity prevents a complete backup.");
            }
            result.put(record.getId(), transferKey);
        }
        return Map.copyOf(result);
    }

    private static String requireStableKey(BaseEntity record) {
        if (record.getId() == null || record.getTransferKey() == null || record.getTransferKey().isBlank()) {
            throw new IllegalStateException("A record without a stable identity prevents a complete backup.");
        }
        return record.getTransferKey();
    }
}
