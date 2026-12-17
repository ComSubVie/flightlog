package com.flightlog.backend.datatransfer;

import com.flightlog.backend.common.web.ApiException;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
class BackupImportIdentityValidator {
    void validate(BackupDocument document, BackupMergeState state) {
        validateUserIdentifiers(document, state);
        validateRegistrations(document, state);
        validateModelImageKeys(document, state);
        validatePilotImageKeys(document, state);
    }

    private void validateUserIdentifiers(BackupDocument document, BackupMergeState state) {
        Set<String> incomingKeys = document.users().stream().map(BackupDocument.UserRecord::key)
                .collect(java.util.stream.Collectors.toSet());
        Map<String, String> usernameOwners = retainedUsernameOwners(state, incomingKeys);
        Map<String, String> emailOwners = retainedEmailOwners(state, incomingKeys);
        document.users().forEach(user -> {
            requireUniqueOwner(usernameOwners, user.username(), user.key(), "username");
            if (user.email() != null) {
                requireUniqueOwner(emailOwners, lower(user.email()), user.key(), "email");
            }
        });
        document.users().forEach(user -> requireNoCrossFieldOwner(usernameOwners, emailOwners, user));
    }

    private Map<String, String> retainedUsernameOwners(BackupMergeState state, Set<String> incomingKeys) {
        Map<String, String> owners = new HashMap<>();
        state.users().values().stream().filter(user -> !incomingKeys.contains(user.getTransferKey()))
                .forEach(user -> owners.put(user.getUsername(), user.getTransferKey()));
        return owners;
    }

    private Map<String, String> retainedEmailOwners(BackupMergeState state, Set<String> incomingKeys) {
        Map<String, String> owners = new HashMap<>();
        state.users().values().stream().filter(user -> !incomingKeys.contains(user.getTransferKey()))
                .filter(user -> user.getEmail() != null)
                .forEach(user -> owners.put(lower(user.getEmail()), user.getTransferKey()));
        return owners;
    }

    private void requireNoCrossFieldOwner(Map<String, String> usernameOwners, Map<String, String> emailOwners,
            BackupDocument.UserRecord user) {
        String usernameOwner = emailOwners.get(lower(user.username()));
        if (usernameOwner != null && !usernameOwner.equals(user.key())) {
            throw ApiException.conflict("A username is already assigned to a different email identity");
        }
        if (user.email() == null) {
            return;
        }
        String emailOwner = usernameOwners.get(lower(user.email()));
        if (emailOwner != null && !emailOwner.equals(user.key())) {
            throw ApiException.conflict("An email is already assigned to a different username identity");
        }
    }

    private String lower(String value) {
        return value.toLowerCase(java.util.Locale.ROOT);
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

    private void validatePilotImageKeys(BackupDocument document, BackupMergeState state) {
        Map<String, String> owners = new HashMap<>();
        state.pilotImages().values().forEach(image ->
                owners.put(image.getPilot().getTransferKey(), image.getTransferKey()));
        for (BackupDocument.PilotImageRecord image : document.pilotImages()) {
            String owner = owners.putIfAbsent(image.pilotKey(), image.key());
            if (owner != null && !owner.equals(image.key())) {
                throw ApiException.conflict("A pilot already has a different image identity");
            }
        }
    }
}
