package com.flightlog.backend.flight;

import com.flightlog.backend.datatransfer.TransferPreviewTokens;
import com.flightlog.backend.user.UserAccount;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import org.springframework.stereotype.Component;

/** Binds an import preview to its actor, file, scope, and affected state. */
@Component
final class FlightImportTokenBinding {
    private final FlightImportStateHasher stateHasher;
    private final TransferPreviewTokens tokens;

    FlightImportTokenBinding(FlightImportStateHasher stateHasher, TransferPreviewTokens tokens) {
        this.stateHasher = stateHasher;
        this.tokens = tokens;
    }

    String create(byte[] bytes, FlightImportRequest request, UserAccount actor) {
        return tokens.create(actor, fileDigest(bytes, request), stateHasher.digest(), request.mode());
    }

    void verify(byte[] bytes, FlightImportRequest request, UserAccount actor) {
        tokens.verify(request.previewToken(), actor, fileDigest(bytes, request),
                stateHasher.digest(), request.mode());
    }

    private String fileDigest(byte[] bytes, FlightImportRequest request) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(request.format().getBytes(StandardCharsets.UTF_8));
            digest.update((byte) 0);
            digest.update(request.mode().getBytes(StandardCharsets.UTF_8));
            digest.update((byte) 0);
            updateScope(digest, request.scope());
            return java.util.HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private void updateScope(MessageDigest digest, FlightImportScope scope) {
        if (scope == null) {
            return;
        }
        digest.update(String.join("\n", scope.pilotKeys()).getBytes(StandardCharsets.UTF_8));
        digest.update((byte) 0);
        digest.update(String.valueOf(scope.fromDate()).getBytes(StandardCharsets.UTF_8));
        digest.update((byte) 0);
        digest.update(String.valueOf(scope.toDate()).getBytes(StandardCharsets.UTF_8));
        digest.update((byte) 0);
    }
}
