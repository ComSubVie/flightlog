package com.flightlog.backend.battery;

import com.flightlog.backend.datatransfer.TransferPreviewTokens;
import com.flightlog.backend.user.UserAccount;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
class BatteryImportTokenBinding {
    private final BatteryImportStateHasher stateHasher;
    private final TransferPreviewTokens tokens;

    BatteryImportTokenBinding(BatteryImportStateHasher stateHasher, TransferPreviewTokens tokens) {
        this.stateHasher = stateHasher;
        this.tokens = tokens;
    }

    String create(byte[] bytes, BatteryImportRequest request, UserAccount actor) {
        return tokens.create(actor, fileDigest(bytes, request), stateHasher.digest(), request.format());
    }

    void verify(byte[] bytes, BatteryImportRequest request, UserAccount actor) {
        tokens.verify(request.previewToken(), actor, fileDigest(bytes, request),
                stateHasher.digest(), request.format());
    }

    boolean hasPreviewTokenShape(String previewToken) {
        if (previewToken == null) {
            return false;
        }
        String[] parts = previewToken.split("\\.", -1);
        return parts.length == 2 && !parts[0].isEmpty() && !parts[1].isEmpty();
    }

    private String fileDigest(byte[] bytes, BatteryImportRequest request) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            updateText(digest, "format");
            updateText(digest, request.format());
            updatePilotIds(digest, "defaults", request.defaultPilotIds());
            updateAssignments(digest, request.assignments());
            updateBytes(digest, bytes);
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private void updateAssignments(MessageDigest digest, Map<String, List<Long>> assignments) {
        List<String> keys = new ArrayList<>(assignments.keySet());
        keys.sort(null);
        for (String key : keys) {
            updateText(digest, "assignment");
            updateText(digest, key);
            updatePilotIds(digest, "assignment-pilots", assignments.get(key));
        }
    }

    private void updatePilotIds(MessageDigest digest, String marker, List<Long> ids) {
        updateText(digest, marker);
        List<Long> sorted = new ArrayList<>(ids);
        sorted.sort(null);
        for (Long id : sorted) {
            updateText(digest, Long.toString(id));
        }
    }

    private void updateText(MessageDigest digest, String value) {
        byte[] bytes = value == null ? new byte[0] : value.getBytes(StandardCharsets.UTF_8);
        updateBytes(digest, bytes);
    }

    private void updateBytes(MessageDigest digest, byte[] bytes) {
        digest.update(java.nio.ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
        digest.update(bytes);
    }
}
