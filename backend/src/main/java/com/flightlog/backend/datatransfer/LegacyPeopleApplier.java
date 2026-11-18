package com.flightlog.backend.datatransfer;

import com.flightlog.backend.audit.AuditService;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.dev.DevSeedData;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.security.AccessPolicy;
import com.flightlog.backend.user.UserAccount;
import java.util.Objects;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class LegacyPeopleApplier {
    private final LegacyMergeRepositories repositories;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final AccessPolicy accessPolicy;

    public LegacyPeopleApplier(LegacyMergeRepositories repositories, PasswordEncoder passwordEncoder,
            AuditService auditService, AccessPolicy accessPolicy) {
        this.repositories = repositories;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.accessPolicy = accessPolicy;
    }

    public boolean apply(DevSeedData data, LegacyMergeRows rows, LegacyMergePlan plan) {
        Long currentUserId = accessPolicy.currentUser().getId();
        boolean currentUserChanged = applyUsers(data, rows, plan.collections().get("users"), currentUserId);
        applyPilots(data, rows, plan.collections().get("pilots"));
        return currentUserChanged;
    }

    private boolean applyUsers(DevSeedData data, LegacyMergeRows rows,
            LegacyMergePlan.CollectionChanges changes, Long currentUserId) {
        boolean currentUserChanged = false;
        for (DevSeedData.User item : data.users()) {
            if (!changes.changed(item.key())) {
                continue;
            }
            boolean create = changes.createKey(item.key());
            UserAccount user = rows.users().get(item.key());
            String hash = user == null || !passwordEncoder.matches(item.password(), user.getPasswordHash())
                    ? passwordEncoder.encode(item.password()) : user.getPasswordHash();
            if (create) {
                user = new UserAccount(item.username(), hash, item.role());
                user.setTransferKey(item.key());
            } else {
                user.updateLegacyIdentity(item.username(), hash, item.role());
            }
            user = repositories.users().saveAndFlush(user);
            rows.users().put(item.key(), user);
            audit(EntityType.USER, user.getId(), create);
            currentUserChanged |= Objects.equals(user.getId(), currentUserId);
        }
        return currentUserChanged;
    }

    private void applyPilots(DevSeedData data, LegacyMergeRows rows,
            LegacyMergePlan.CollectionChanges changes) {
        for (DevSeedData.Pilot item : data.pilots()) {
            if (!changes.changed(item.key())) {
                continue;
            }
            boolean create = changes.createKey(item.key());
            Pilot pilot = rows.pilots().get(item.key());
            if (create) {
                pilot = new Pilot(item.name(), item.description(), item.registration());
                pilot.setTransferKey(item.key());
            } else {
                pilot.update(item.name(), item.description(), item.registration());
                pilot.getManagers().clear();
            }
            item.managerKeys().stream().map(rows.users()::get).forEach(pilot.getManagers()::add);
            pilot = repositories.pilots().saveAndFlush(pilot);
            rows.pilots().put(item.key(), pilot);
            audit(EntityType.PILOT, pilot.getId(), create);
        }
    }

    private void audit(EntityType type, Long id, boolean create) {
        auditService.record(type, id, create ? "LEGACY_MERGE_CREATED" : "LEGACY_MERGE_UPDATED",
                create ? "Legacy seed record created" : "Legacy seed record updated");
    }
}
