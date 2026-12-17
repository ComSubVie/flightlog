package com.flightlog.backend.datatransfer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.flightlog.backend.common.persistence.BaseEntity;
import com.flightlog.backend.user.UserAccount;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Comparator;
import org.springframework.stereotype.Component;

@Component
class BackupMergeStateFingerprint {
    private final ObjectMapper objectMapper = JsonMapper.builder().addModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).build();

    String create(BackupMergeState state) {
        SnapshotFingerprint snapshot = new SnapshotFingerprint(state.document(), identities(state.users()),
                identities(state.pilots()), identities(state.models()), identities(state.batteries()),
                identities(state.airfields()), identities(state.flights()), identities(state.charges()),
                identities(state.maintenance()), identities(state.images()), identities(state.pilotImages()),
                identities(state.comments()), identities(state.audits()));
        try {
            byte[] content = objectMapper.writeValueAsBytes(snapshot);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (JsonProcessingException | NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Could not fingerprint complete backup state", exception);
        }
    }

    private List<Identity> identities(Map<String, ? extends BaseEntity> rows) {
        return rows.values().stream().map(row -> new Identity(row.getTransferKey(), row.getId(), row.getVersion(),
                        row instanceof UserAccount user ? user.getSessionEpoch() : null))
                .sorted(Comparator.comparing(Identity::key)).toList();
    }

    private record Identity(String key, Long id, Long version, Long sessionEpoch) {
    }

    private record SnapshotFingerprint(BackupDocument document,
            List<Identity> users, List<Identity> pilots, List<Identity> models, List<Identity> batteries,
            List<Identity> airfields, List<Identity> flights, List<Identity> charges,
            List<Identity> maintenance, List<Identity> images, List<Identity> pilotImages,
            List<Identity> comments, List<Identity> audits) {
    }
}
