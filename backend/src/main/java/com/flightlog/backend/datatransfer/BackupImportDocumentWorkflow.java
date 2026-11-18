package com.flightlog.backend.datatransfer;

import com.flightlog.backend.user.UserAccount;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.stereotype.Component;

@Component
class BackupImportDocumentWorkflow {
    private final BackupImportDocumentProcessor processor;
    private final BackupImportStateReader stateReader;
    private final BackupImportCounts counts;
    private final BackupImportDocumentApplier applier;
    private final BackupImportPreviewBinding previewBinding;

    BackupImportDocumentWorkflow(BackupImportDocumentProcessor processor, BackupImportStateReader stateReader,
            BackupImportCounts counts, BackupImportDocumentApplier applier,
            BackupImportPreviewBinding previewBinding) {
        this.processor = processor;
        this.stateReader = stateReader;
        this.counts = counts;
        this.applier = applier;
        this.previewBinding = previewBinding;
    }

    LegacyMergePreviewResponse preview(byte[] bytes) {
        BackupDocument document = processor.parse(bytes);
        BackupMergeState state = stateReader.read();
        processor.validate(document, state);
        return new LegacyMergePreviewResponse(previewBinding.create(digest(bytes), stateReader.fingerprint(state)),
                counts.calculate(document, state.document()));
    }

    LegacyMergeImportResponse importDocument(byte[] bytes, String token) {
        BackupDocument document = processor.parse(bytes);
        BackupMergeState state = stateReader.read();
        processor.validate(document, state);
        previewBinding.verify(token, digest(bytes), stateReader.fingerprint(state));
        UserAccount currentUser = previewBinding.currentUser();
        boolean reauthenticate = changedCurrentUser(document, state.document(), currentUser);
        var countsResult = counts.calculate(document, state.document());
        applier.apply(document, state, currentUser);
        return new LegacyMergeImportResponse(countsResult, reauthenticate);
    }

    private boolean changedCurrentUser(BackupDocument incoming, BackupDocument current, UserAccount user) {
        BackupDocument.UserRecord existing = current.users().stream()
                .filter(row -> row.key().equals(user.getTransferKey())).findFirst().orElse(null);
        BackupDocument.UserRecord update = incoming.users().stream()
                .filter(row -> row.key().equals(user.getTransferKey())).findFirst().orElse(null);
        return update != null && !update.equals(existing);
    }

    private String digest(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("File digest is unavailable", exception);
        }
    }
}
