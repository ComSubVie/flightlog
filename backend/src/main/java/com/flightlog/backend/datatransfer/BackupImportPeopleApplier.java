package com.flightlog.backend.datatransfer;

import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.user.UserAccount;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
class BackupImportPeopleApplier {
    private final BackupMergeRepositories repositories;

    BackupImportPeopleApplier(BackupMergeRepositories repositories) {
        this.repositories = repositories;
    }

    boolean apply(BackupDocument incoming, BackupMergeApplyState state, BackupDocument current, boolean replacing) {
        boolean usersChanged = applyUsers(incoming, state, current, replacing);
        boolean pilotsChanged = applyPilots(incoming, state, current);
        return usersChanged || pilotsChanged;
    }

    private boolean applyUsers(BackupDocument document, BackupMergeApplyState state, BackupDocument current,
            boolean replacing) {
        Map<String, BackupDocument.UserRecord> old = map(current.users(), BackupDocument.UserRecord::key);
        Set<String> incomingKeys = document.users().stream().map(BackupDocument.UserRecord::key)
                .collect(java.util.stream.Collectors.toSet());
        Set<String> finalNames = document.users().stream().map(BackupDocument.UserRecord::username)
                .collect(java.util.stream.Collectors.toSet());
        boolean changed = stageUsernameReassignments(incomingKeys, finalNames, document, state);
        for (BackupDocument.UserRecord item : document.users()) {
            changed |= applyUser(item, old.get(item.key()), state, replacing);
        }
        return changed;
    }

    private boolean applyUser(BackupDocument.UserRecord item, BackupDocument.UserRecord previous,
            BackupMergeApplyState state, boolean replacing) {
        BackupDocument.UserRecord effective = effectiveUser(item, previous);
        if (effective.equals(previous)) {
            return false;
        }
        UserAccount row = state.users().get(item.key());
        if (row == null) {
            row = new UserAccount(effective.username(), effective.name(), effective.email(),
                    effective.passwordHash(), effective.role());
            row.setTransferKey(item.key());
            if (replacing) {
                row.invalidateSessions();
            }
        } else {
            boolean identityChanged = identityChanged(row, effective);
            row.restoreIdentity(effective.username(), effective.name(), effective.email(),
                    effective.passwordHash(), effective.role());
            if (identityChanged) {
                row.invalidateSessions();
            }
        }
        state.users().put(item.key(), repositories.users().saveAndFlush(row));
        return true;
    }

    private boolean identityChanged(UserAccount row, BackupDocument.UserRecord effective) {
        if (!effective.username().equals(row.getUsername())) {
            return true;
        }
        if (!java.util.Objects.equals(effective.email(), row.getEmail())) {
            return true;
        }
        if (!effective.passwordHash().equals(row.getPasswordHash())) {
            return true;
        }
        return effective.role() != row.getRole();
    }

    private BackupDocument.UserRecord effectiveUser(BackupDocument.UserRecord item,
            BackupDocument.UserRecord previous) {
        BackupDocument.UserRecord effective = new BackupDocument.UserRecord();
        effective.setKey(item.key());
        effective.setUsername(item.username());
        effective.setNameForExport(item.namePresent() ? item.name()
                : previous == null ? item.username() : previous.name());
        effective.setEmailForExport(item.emailPresent() ? item.email()
                : previous == null ? null : previous.email());
        effective.setPasswordHash(item.passwordHash());
        effective.setRole(item.role());
        return effective;
    }

    private boolean stageUsernameReassignments(Set<String> incomingKeys, Set<String> finalNames,
            BackupDocument document, BackupMergeApplyState state) {
        boolean changed = false;
        for (UserAccount existing : new ArrayList<>(state.users().values())) {
            boolean reassigned = document.users().stream().anyMatch(item -> !item.key().equals(existing.getTransferKey())
                    && item.username().equals(existing.getUsername()));
            if (!incomingKeys.contains(existing.getTransferKey()) || !reassigned) {
                continue;
            }
            String temporary = temporaryName(finalNames, state.users());
            existing.restoreIdentity(temporary, existing.getName(), existing.getEmail(), existing.getPasswordHash(),
                    existing.getRole());
            state.users().put(existing.getTransferKey(), repositories.users().saveAndFlush(existing));
            changed = true;
        }
        return changed;
    }

    private String temporaryName(Set<String> finalNames, Map<String, UserAccount> users) {
        Set<String> used = new HashSet<>(finalNames);
        users.values().forEach(user -> used.add(user.getUsername()));
        String temporary = "merge" + java.util.UUID.randomUUID().toString().replace("-", "");
        while (used.contains(temporary)) {
            temporary = "merge" + java.util.UUID.randomUUID().toString().replace("-", "");
        }
        return temporary;
    }

    private boolean applyPilots(BackupDocument document, BackupMergeApplyState state, BackupDocument current) {
        Map<String, BackupDocument.PilotRecord> old = map(current.pilots(), BackupDocument.PilotRecord::key);
        Set<String> incomingKeys = document.pilots().stream().map(BackupDocument.PilotRecord::key)
                .collect(java.util.stream.Collectors.toSet());
        Set<String> finalRegistrations = document.pilots().stream().map(BackupDocument.PilotRecord::registration)
                .filter(Objects::nonNull).collect(java.util.stream.Collectors.toSet());
        boolean changed = stageRegistrationReassignments(incomingKeys, finalRegistrations, document, state);
        for (BackupDocument.PilotRecord item : document.pilots()) {
            if (item.equals(old.get(item.key()))) {
                continue;
            }
            Pilot row = state.pilots().get(item.key());
            if (row == null) {
                row = new Pilot(item.name(), item.description(), item.registration());
                row.setTransferKey(item.key());
            } else {
                row.update(item.name(), item.description(), item.registration());
                row.getManagers().clear();
            }
            item.managerKeys().stream().map(state.users()::get).forEach(row.getManagers()::add);
            state.pilots().put(item.key(), repositories.pilots().saveAndFlush(row));
            changed = true;
        }
        return changed;
    }

    private boolean stageRegistrationReassignments(Set<String> incomingKeys, Set<String> finalRegistrations,
            BackupDocument document, BackupMergeApplyState state) {
        boolean changed = false;
        for (Pilot existing : new ArrayList<>(state.pilots().values())) {
            if (existing.getRegistration() == null) {
                continue;
            }
            boolean reassigned = document.pilots().stream().anyMatch(item ->
                    !item.key().equals(existing.getTransferKey())
                            && existing.getRegistration().equals(item.registration()));
            if (!incomingKeys.contains(existing.getTransferKey()) || !reassigned) {
                continue;
            }
            String temporary = java.util.UUID.randomUUID().toString();
            while (finalRegistrations.contains(temporary)) {
                temporary = java.util.UUID.randomUUID().toString();
            }
            existing.update(existing.getName(), existing.getDescription(), temporary);
            state.pilots().put(existing.getTransferKey(), repositories.pilots().saveAndFlush(existing));
            changed = true;
        }
        return changed;
    }

    private <T> Map<String, T> map(java.util.List<T> values, java.util.function.Function<T, String> key) {
        return values.stream().collect(java.util.stream.Collectors.toMap(key, value -> value));
    }
}
