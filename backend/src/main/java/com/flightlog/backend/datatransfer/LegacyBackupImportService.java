package com.flightlog.backend.datatransfer;

import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.dev.DevSeedData;
import com.flightlog.backend.security.AccessPolicy;
import com.flightlog.backend.user.UserAccount;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class LegacyBackupImportService {
    public static final long MAX_FILE_BYTES = 64L * 1024 * 1024;
    private final LegacySeedParser parser;
    private final LegacyMergeState mergeState;
    private final LegacyMergePlanner planner;
    private final LegacyPreviewTokens previewTokens;
    private final AccessPolicy accessPolicy;

    public LegacyBackupImportService(LegacySeedParser parser, LegacyMergeState mergeState,
            LegacyMergePlanner planner, LegacyPreviewTokens previewTokens, AccessPolicy accessPolicy) {
        this.parser = parser;
        this.mergeState = mergeState;
        this.planner = planner;
        this.previewTokens = previewTokens;
        this.accessPolicy = accessPolicy;
    }

    @Transactional(readOnly = true, isolation = Isolation.SERIALIZABLE)
    @PreAuthorize("hasRole('ADMIN')")
    public LegacyMergePreviewResponse preview(MultipartFile file, String mode) {
        if ("replace".equals(mode)) {
            byte[] bytes = readFile(file);
            return planner.previewReplacement(parser.parse(bytes), bytes);
        }
        requireMergeMode(mode);
        byte[] bytes = readFile(file);
        DevSeedData data = parser.parse(bytes);
        LegacyMergeState.Snapshot state = mergeState.read();
        var counts = planner.count(data, state);
        UserAccount user = accessPolicy.currentUser();
        return new LegacyMergePreviewResponse(previewTokens.create(user, digest(bytes), state.fingerprint()), counts);
    }

    @Transactional(isolation = Isolation.SERIALIZABLE)
    @PreAuthorize("hasRole('ADMIN')")
    public LegacyMergeImportResponse importLegacy(MultipartFile file, String mode, String previewToken) {
        return importLegacy(file, mode, previewToken, false);
    }

    @Transactional(isolation = Isolation.SERIALIZABLE)
    @PreAuthorize("hasRole('ADMIN')")
    public LegacyMergeImportResponse importLegacy(MultipartFile file, String mode, String previewToken,
            Boolean confirmReplace) {
        if ("replace".equals(mode)) {
            byte[] bytes = readFile(file);
            return planner.importReplacement(parser.parse(bytes), bytes, previewToken, confirmReplace);
        }
        requireMergeMode(mode);
        byte[] bytes = readFile(file);
        DevSeedData data = parser.parse(bytes);
        mergeState.lockFlightWrites();
        LegacyMergeState.Snapshot state = mergeState.read();
        UserAccount user = accessPolicy.currentUser();
        previewTokens.verify(previewToken, user, digest(bytes), state.fingerprint());
        return planner.apply(data, state);
    }

    private void requireMergeMode(String mode) {
        if (!"merge".equals(mode)) {
            throw ApiException.badRequest("Only merge mode is supported");
        }
    }

    private byte[] readFile(MultipartFile file) {
        if (file == null || file.getSize() > MAX_FILE_BYTES) {
            throw ApiException.badRequest("File must not exceed 64 MiB");
        }
        try {
            byte[] bytes = file.getBytes();
            if (bytes.length > MAX_FILE_BYTES) {
                throw ApiException.badRequest("File must not exceed 64 MiB");
            }
            return bytes;
        } catch (java.io.IOException exception) {
            throw ApiException.badRequest("Legacy seed file could not be read");
        }
    }

    private String digest(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("File digest is unavailable", exception);
        }
    }
}
