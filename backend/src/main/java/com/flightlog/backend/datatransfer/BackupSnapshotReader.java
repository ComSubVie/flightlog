package com.flightlog.backend.datatransfer;

import java.util.List;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
class BackupSnapshotReader {
    private final BackupDirectorySnapshotReader directoryReader;
    private final BackupRelatedSnapshotReader relatedReader;
    private final BackupActivitySnapshotReader activityReader;

    BackupSnapshotReader(
            BackupDirectorySnapshotReader directoryReader,
            BackupRelatedSnapshotReader relatedReader,
            BackupActivitySnapshotReader activityReader) {
        this.directoryReader = directoryReader;
        this.relatedReader = relatedReader;
        this.activityReader = activityReader;
    }

    BackupSnapshot read() {
        BackupDirectorySnapshotReader.DirectoryRecords directory = directoryReader.read();
        BackupRelatedSnapshotReader.RelatedRecords related = relatedReader.read();
        BackupActivitySnapshotReader.ActivityRecords activity = activityReader.read();
        return new BackupSnapshot(
                directory.users(),
                directory.pilots(),
                directory.models(),
                directory.batteries(),
                directory.airfields(),
                related.flights(),
                related.charges(),
                related.maintenanceEntries(),
                related.modelImages(),
                related.pilotImages(),
                activity.comments(),
                activity.auditEntries(),
                retainedTargets(activity));
    }

    private List<BackupRetainedTargetSnapshot> retainedTargets(
            BackupActivitySnapshotReader.ActivityRecords activity) {
        Map<String, BackupRetainedTargetSnapshot> retained = new LinkedHashMap<>();
        activity.comments().stream().filter(comment -> comment.getHistoricalTargetKey() != null)
                .forEach(comment -> addRetained(retained, comment.getEntityType(), comment.getEntityId(),
                        comment.getHistoricalTargetKey()));
        activity.auditEntries().stream().filter(entry -> entry.getHistoricalTargetKey() != null)
                .forEach(entry -> addRetained(retained, entry.getEntityType(), entry.getEntityId(),
                        entry.getHistoricalTargetKey()));
        return new ArrayList<>(retained.values());
    }

    private void addRetained(Map<String, BackupRetainedTargetSnapshot> retained,
            com.flightlog.backend.common.engagement.EntityType type, Long sourceId, String key) {
        String identity = type.name() + "\u0000" + key;
        BackupRetainedTargetSnapshot target = new BackupRetainedTargetSnapshot(type, sourceId, key);
        BackupRetainedTargetSnapshot previous = retained.putIfAbsent(identity, target);
        if (previous != null && !previous.sourceId().equals(sourceId)) {
            throw new IllegalStateException("A retained stable target has contradictory source IDs.");
        }
    }
}
