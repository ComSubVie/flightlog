package com.flightlog.backend.datatransfer;

import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.security.AccessPolicy;
import org.springframework.stereotype.Component;

@Component
class BackupImportPreviewBinding {
    private final TransferPreviewTokens tokens;
    private final AccessPolicy accessPolicy;

    BackupImportPreviewBinding(TransferPreviewTokens tokens, AccessPolicy accessPolicy) {
        this.tokens = tokens;
        this.accessPolicy = accessPolicy;
    }

    UserAccount currentUser() {
        return accessPolicy.currentUser();
    }

    String create(String fileDigest, String stateDigest) {
        return create(fileDigest, stateDigest, "merge");
    }

    String create(String fileDigest, String stateDigest, String mode) {
        return tokens.create(currentUser(), fileDigest, stateDigest, mode);
    }

    void verify(String token, String fileDigest, String stateDigest) {
        verify(token, fileDigest, stateDigest, "merge");
    }

    void verify(String token, String fileDigest, String stateDigest, String mode) {
        tokens.verify(token, currentUser(), fileDigest, stateDigest, mode);
    }
}
