package com.flightlog.backend.datatransfer;

import com.flightlog.backend.user.UserAccount;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.stereotype.Component;

@Component
class BackupImportDocumentWorkflow {
    private static final String REPLACE_MODE = "replace";
    private final BackupImportDocumentProcessor processor;
    private final BackupImportStateReader stateReader;
    private final BackupImportCounts counts;
    private final BackupImportApplicationApplier applicationApplier;
    private final BackupImportPreviewBinding previewBinding;

    BackupImportDocumentWorkflow(BackupImportDocumentProcessor processor, BackupImportStateReader stateReader,
            BackupImportCounts counts, BackupImportPreviewBinding previewBinding,
            BackupImportApplicationApplier applicationApplier) {
        this.processor = processor;
        this.stateReader = stateReader;
        this.counts = counts;
        this.previewBinding = previewBinding;
        this.applicationApplier = applicationApplier;
    }

    LegacyMergePreviewResponse preview(byte[] bytes) {
        return preview(processor.parse(bytes), bytes, "merge");
    }

    LegacyMergePreviewResponse preview(byte[] bytes, String mode) {
        return preview(processor.parse(bytes), bytes, mode);
    }

    LegacyMergePreviewResponse preview(BackupDocument document, byte[] bytes, String mode) {
        BackupMergeState state = stateReader.read();
        processor.validate(document, validationState(state, mode));
        requireAdministrator(document, mode);
        return new LegacyMergePreviewResponse(previewBinding.create(digest(bytes), stateReader.fingerprint(state), mode),
                mode.equals(REPLACE_MODE) ? java.util.Map.of() : counts.calculate(document, state.document()),
                mode.equals(REPLACE_MODE) ? counts.replacement(document, state.document()) : java.util.Map.of());
    }

    LegacyMergeImportResponse importDocument(byte[] bytes, String token) {
        return importDocument(bytes, "merge", token, false);
    }

    LegacyMergeImportResponse importDocument(byte[] bytes, String mode, String token, boolean confirmed) {
        return importDocument(processor.parse(bytes), bytes, mode, token, confirmed);
    }

    LegacyMergeImportResponse importDocument(BackupDocument document, byte[] bytes, String mode, String token,
            boolean confirmed) {
        if (mode.equals(REPLACE_MODE) && !confirmed) {
            throw com.flightlog.backend.common.web.ApiException.badRequest(
                    "Explicit confirmation is required to replace application data");
        }
        stateReader.lockFlightWrites();
        BackupMergeState state = stateReader.read();
        processor.validate(document, validationState(state, mode));
        requireAdministrator(document, mode);
        previewBinding.verify(token, digest(bytes), stateReader.fingerprint(state), mode);
        UserAccount currentUser = previewBinding.currentUser();
        var countsResult = mode.equals(REPLACE_MODE) ? java.util.Map.<String, LegacyMergeCounts>of()
                : counts.calculate(document, state.document());
        var replacementResult = mode.equals(REPLACE_MODE) ? counts.replacement(document, state.document())
                : java.util.Map.<String, BackupReplaceCounts>of();
        if (mode.equals(REPLACE_MODE)) {
            applicationApplier.replace(document);
            return new LegacyMergeImportResponse(countsResult, true, replacementResult);
        }
        boolean reauthenticate = changedCurrentUser(document, state.document(), currentUser);
        applicationApplier.merge(document, state, currentUser);
        return new LegacyMergeImportResponse(countsResult, reauthenticate);
    }

    private BackupMergeState validationState(BackupMergeState state, String mode) {
        return mode.equals(REPLACE_MODE) ? stateReader.empty() : state;
    }

    private void requireAdministrator(BackupDocument document, String mode) {
        if (mode.equals(REPLACE_MODE) && document.users().stream()
                .noneMatch(user -> user.role() == com.flightlog.backend.user.UserRole.ADMIN)) {
            throw com.flightlog.backend.common.web.ApiException.badRequest(
                    "Replacement must contain at least one administrator account");
        }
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
