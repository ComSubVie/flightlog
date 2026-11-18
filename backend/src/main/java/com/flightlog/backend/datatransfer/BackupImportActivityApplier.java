package com.flightlog.backend.datatransfer;

import com.flightlog.backend.audit.AuditEntry;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.comment.Comment;
import com.flightlog.backend.common.persistence.BaseEntity;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Component;

@Component
class BackupImportActivityApplier {
    private final BackupImportPersistence persistence;

    BackupImportActivityApplier(BackupImportPersistence persistence) {
        this.persistence = persistence;
    }

    boolean apply(BackupDocument document, BackupMergeApplyState state, BackupDocument current) {
        Map<EntityType, Map<String, Long>> targets = targetIds(document, state);
        boolean commentsChanged = applyComments(document, state, current, targets);
        boolean auditsChanged = applyAudits(document, state, current, targets);
        return commentsChanged || auditsChanged;
    }

    private Map<EntityType, Map<String, Long>> targetIds(BackupDocument document, BackupMergeApplyState state) {
        Map<EntityType, Map<String, Long>> targets = new EnumMap<>(EntityType.class);
        targets.put(EntityType.USER, ids(state.users()));
        targets.put(EntityType.PILOT, ids(state.pilots()));
        targets.put(EntityType.MODEL, ids(state.models()));
        targets.put(EntityType.BATTERY, ids(state.batteries()));
        targets.put(EntityType.AIRFIELD, ids(state.airfields()));
        targets.put(EntityType.FLIGHT, ids(state.flights()));
        targets.put(EntityType.MAINTENANCE, ids(state.maintenance()));
        Map<EntityType, Map<String, Long>> retained = retainedIds(state);
        java.util.Set<Long> usedIds = new java.util.HashSet<>();
        retained.values().forEach(values -> usedIds.addAll(values.values()));
        long next = -1;
        for (BackupDocument.HistoricalTargetRecord target : document.historicalTargets()) {
            Long id = retained.getOrDefault(target.type(), Map.of()).get(target.key());
            if (id == null) {
                while (usedIds.contains(next)) {
                    next--;
                }
                id = next--;
                usedIds.add(id);
            }
            targets.get(target.type()).put(target.key(), id);
        }
        return targets;
    }

    private Map<EntityType, Map<String, Long>> retainedIds(BackupMergeApplyState state) {
        Map<EntityType, Map<String, Long>> retained = new EnumMap<>(EntityType.class);
        state.comments().values().stream().filter(comment -> comment.getHistoricalTargetKey() != null)
                .forEach(comment -> addRetained(retained, comment.getEntityType(), comment.getHistoricalTargetKey(),
                        comment.getEntityId()));
        state.audits().values().stream().filter(audit -> audit.getHistoricalTargetKey() != null)
                .forEach(audit -> addRetained(retained, audit.getEntityType(), audit.getHistoricalTargetKey(),
                        audit.getEntityId()));
        return retained;
    }

    private void addRetained(Map<EntityType, Map<String, Long>> retained, EntityType type, String key, Long id) {
        retained.computeIfAbsent(type, unused -> new HashMap<>()).put(key, id);
    }

    private Map<String, Long> ids(Map<String, ? extends BaseEntity> records) {
        Map<String, Long> result = new HashMap<>();
        records.forEach((key, row) -> result.put(key, row.getId()));
        return result;
    }

    private boolean applyComments(BackupDocument document, BackupMergeApplyState state, BackupDocument current,
            Map<EntityType, Map<String, Long>> targets) {
        Map<String, BackupDocument.CommentRecord> old = index(current.comments(), BackupDocument.CommentRecord::key);
        boolean changed = false;
        for (BackupDocument.CommentRecord item : document.comments()) {
            if (item.equals(old.get(item.key()))) {
                continue;
            }
            Long id = targets.getOrDefault(item.targetType(), Map.of()).get(item.targetKey());
            Comment row = state.comments().get(item.key());
            if (row == null) {
                row = new Comment(item.targetType(), id, item.authorUsername(), item.text(), item.createdAt());
                row.setTransferKey(item.key());
            }
            row.restoreBackupFields(new Comment.BackupValues(item.targetType(), id,
                    historicalKey(document, item.targetType(), item.targetKey()), item.authorUsername(),
                    item.text(), item.createdAt()));
            state.comments().put(item.key(), persistence.comments().saveAndFlush(row));
            changed = true;
        }
        return changed;
    }

    private boolean applyAudits(BackupDocument document, BackupMergeApplyState state, BackupDocument current,
            Map<EntityType, Map<String, Long>> targets) {
        Map<String, BackupDocument.AuditRecord> old = index(current.auditEntries(), BackupDocument.AuditRecord::key);
        boolean changed = false;
        for (BackupDocument.AuditRecord item : document.auditEntries()) {
            if (item.equals(old.get(item.key()))) {
                continue;
            }
            Long id = targets.getOrDefault(item.targetType(), Map.of()).get(item.targetKey());
            AuditEntry row = state.audits().get(item.key());
            if (row == null) {
                row = new AuditEntry(item.targetType(), id, item.actorUsername(), item.action(), item.summary());
                row.setTransferKey(item.key());
            }
            row.restoreBackupFields(new AuditEntry.BackupValues(item.targetType(), id,
                    historicalKey(document, item.targetType(), item.targetKey()), item.actorUsername(),
                    item.action(), item.summary(), item.createdAt()));
            state.audits().put(item.key(), persistence.audits().saveAndFlush(row));
            changed = true;
        }
        return changed;
    }

    private String historicalKey(BackupDocument document, EntityType type, String key) {
        return document.historicalTargets().stream().anyMatch(target -> target.type() == type
                && target.key().equals(key)) ? key : null;
    }

    private <T> Map<String, T> index(java.util.List<T> rows, Function<T, String> key) {
        return rows.stream().collect(java.util.stream.Collectors.toMap(key, value -> value));
    }
}
