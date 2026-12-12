package com.flightlog.backend.datatransfer;

import java.util.Map;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"collections", "currentUserMustReauthenticate", "replacement"})
public record BackupMergeImportResponse(Map<String, BackupMergeCounts> collections,
        boolean currentUserMustReauthenticate, Map<String, BackupReplaceCounts> replacement) {
    public BackupMergeImportResponse(Map<String, BackupMergeCounts> collections,
            boolean currentUserMustReauthenticate) {
        this(collections, currentUserMustReauthenticate, Map.of());
    }
}
