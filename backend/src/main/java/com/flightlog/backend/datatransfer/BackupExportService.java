package com.flightlog.backend.datatransfer;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BackupExportService {
    private final BackupSnapshotReader snapshotReader;
    private final BackupDocumentAssembler documentAssembler;

    public BackupExportService(BackupSnapshotReader snapshotReader, BackupDocumentAssembler documentAssembler) {
        this.snapshotReader = snapshotReader;
        this.documentAssembler = documentAssembler;
    }

    @Transactional(readOnly = true, isolation = Isolation.SERIALIZABLE)
    @PreAuthorize("hasRole('ADMIN')")
    public BackupDocument export() {
        return documentAssembler.assemble(snapshotReader.read());
    }
}
