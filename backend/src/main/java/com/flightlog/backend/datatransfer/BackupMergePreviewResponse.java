package com.flightlog.backend.datatransfer;

import java.util.Map;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"previewToken", "collections", "replacement"})
public record BackupMergePreviewResponse(String previewToken, Map<String, BackupMergeCounts> collections,
        Map<String, BackupReplaceCounts> replacement) {
    public BackupMergePreviewResponse(String previewToken, Map<String, BackupMergeCounts> collections) {
        this(previewToken, collections, Map.of());
    }
}
