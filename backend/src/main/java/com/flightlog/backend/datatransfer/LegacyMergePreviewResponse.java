package com.flightlog.backend.datatransfer;

import java.util.Map;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"previewToken", "collections", "replacement"})
public record LegacyMergePreviewResponse(String previewToken, Map<String, LegacyMergeCounts> collections,
        Map<String, BackupReplaceCounts> replacement) {
    public LegacyMergePreviewResponse(String previewToken, Map<String, LegacyMergeCounts> collections) {
        this(previewToken, collections, Map.of());
    }
}
