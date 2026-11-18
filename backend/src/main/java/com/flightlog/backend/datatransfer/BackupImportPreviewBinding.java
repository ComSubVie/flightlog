package com.flightlog.backend.datatransfer;

import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.security.AccessPolicy;
import org.springframework.stereotype.Component;

@Component
class BackupImportPreviewBinding {
    private final LegacyPreviewTokens tokens;
    private final AccessPolicy accessPolicy;

    BackupImportPreviewBinding(LegacyPreviewTokens tokens, AccessPolicy accessPolicy) {
        this.tokens = tokens;
        this.accessPolicy = accessPolicy;
    }

    UserAccount currentUser() {
        return accessPolicy.currentUser();
    }

    String create(String fileDigest, String stateDigest) {
        return tokens.create(currentUser(), fileDigest, stateDigest);
    }

    void verify(String token, String fileDigest, String stateDigest) {
        tokens.verify(token, currentUser(), fileDigest, stateDigest);
    }
}
