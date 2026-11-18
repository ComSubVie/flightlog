package com.flightlog.backend.datatransfer;

import java.util.Map;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"collections", "currentUserMustReauthenticate"})
public record LegacyMergeImportResponse(Map<String, LegacyMergeCounts> collections,
        boolean currentUserMustReauthenticate) {
}
