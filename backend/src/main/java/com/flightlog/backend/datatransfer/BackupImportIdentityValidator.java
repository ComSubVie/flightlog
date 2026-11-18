package com.flightlog.backend.datatransfer;

import com.flightlog.backend.common.web.ApiException;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
class BackupImportIdentityValidator {
    void validate(BackupDocument document, BackupMergeState state) {
        validateUsernames(document, state);
        validateRegistrations(document, state);
        validateModelImageKeys(document, state);
    }

    private void validateUsernames(BackupDocument document, BackupMergeState state) {
        Set<String> incomingKeys = document.users().stream().map(BackupDocument.UserRecord::key)
                .collect(java.util.stream.Collectors.toSet());
        Map<String, String> owners = new HashMap<>();
        state.users().values().stream().filter(user -> !incomingKeys.contains(user.getTransferKey()))
                .forEach(user -> owners.put(user.getUsername(), user.getTransferKey()));
        document.users().forEach(user -> requireUniqueOwner(owners, user.username(), user.key(), "username"));
    }

    private void validateRegistrations(BackupDocument document, BackupMergeState state) {
        Set<String> incomingKeys = document.pilots().stream().map(BackupDocument.PilotRecord::key)
                .collect(java.util.stream.Collectors.toSet());
        Map<String, String> owners = new HashMap<>();
        state.pilots().values().stream()
                .filter(pilot -> pilot.getRegistration() != null && !incomingKeys.contains(pilot.getTransferKey()))
                .forEach(pilot -> owners.put(pilot.getRegistration(), pilot.getTransferKey()));
        document.pilots().stream().filter(pilot -> pilot.registration() != null)
                .forEach(pilot -> requireUniqueOwner(owners, pilot.registration(), pilot.key(), "registration"));
    }

    private void requireUniqueOwner(Map<String, String> owners, String identity, String key, String name) {
        String owner = owners.putIfAbsent(identity, key);
        if (owner != null && !owner.equals(key)) {
            throw ApiException.conflict("A " + name + " is already assigned to a different transfer identity");
        }
    }

    private void validateModelImageKeys(BackupDocument document, BackupMergeState state) {
        Map<String, String> owners = new HashMap<>();
        state.images().values().forEach(image ->
                owners.put(image.getModel().getTransferKey(), image.getTransferKey()));
        for (BackupDocument.ModelImageRecord image : document.modelImages()) {
            String owner = owners.putIfAbsent(image.modelKey(), image.key());
            if (owner != null && !owner.equals(image.key())) {
                throw ApiException.conflict("A model already has a different image identity");
            }
        }
    }
}
