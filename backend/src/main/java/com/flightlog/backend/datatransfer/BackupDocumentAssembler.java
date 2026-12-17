package com.flightlog.backend.datatransfer;

import org.springframework.stereotype.Component;

@Component
class BackupDocumentAssembler {
    private final BackupDirectoryRecordMapper directoryMapper;
    private final BackupRelatedRecordMapper relatedMapper;
    private final BackupActivityRecordMapper activityMapper;

    BackupDocumentAssembler(
            BackupDirectoryRecordMapper directoryMapper,
            BackupRelatedRecordMapper relatedMapper,
            BackupActivityRecordMapper activityMapper) {
        this.directoryMapper = directoryMapper;
        this.relatedMapper = relatedMapper;
        this.activityMapper = activityMapper;
    }

    BackupDocument assemble(BackupSnapshot snapshot) {
        BackupReferenceIndex references = BackupReferenceIndex.from(snapshot);
        return new BackupDocument(
                1,
                directoryMapper.users(snapshot, references),
                directoryMapper.pilots(snapshot, references),
                directoryMapper.models(snapshot, references),
                directoryMapper.batteries(snapshot, references),
                directoryMapper.airfields(snapshot, references),
                relatedMapper.flights(snapshot, references),
                relatedMapper.charges(snapshot, references),
                relatedMapper.maintenanceEntries(snapshot, references),
                relatedMapper.modelImages(snapshot, references),
                relatedMapper.pilotImages(snapshot, references),
                activityMapper.comments(snapshot, references),
                activityMapper.auditEntries(snapshot, references),
                BackupReferenceIndex.historicalTargets(snapshot), null);
    }
}
