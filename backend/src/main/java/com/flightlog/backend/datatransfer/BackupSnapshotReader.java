package com.flightlog.backend.datatransfer;

import java.util.List;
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
                activity.comments(),
                activity.auditEntries(),
                List.of());
    }
}
