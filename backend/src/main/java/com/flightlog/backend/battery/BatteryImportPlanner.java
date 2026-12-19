package com.flightlog.backend.battery;

import com.flightlog.backend.audit.AuditService;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.security.AccessPolicy;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserRole;
import java.util.HashSet;
import java.util.Set;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

@Component
class BatteryImportPlanner {
    private final BatteryImportStateHasher stateHasher;
    private final AccessPolicy accessPolicy;
    private final BatteryRepository batteryRepository;
    private final ChargeRepository chargeRepository;
    private final AuditService auditService;

    BatteryImportPlanner(BatteryImportStateHasher stateHasher, AccessPolicy accessPolicy,
            BatteryRepository batteryRepository, ChargeRepository chargeRepository, AuditService auditService) {
        this.stateHasher = stateHasher;
        this.accessPolicy = accessPolicy;
        this.batteryRepository = batteryRepository;
        this.chargeRepository = chargeRepository;
        this.auditService = auditService;
    }

    BatteryImportPlan plan(BatteryTransferDocument document, BatteryImportRequest request, UserAccount actor) {
        BatteryImportStateHasher.LoadedState state = stateHasher.loadState();
        authorizeSelections(request, state, actor);
        authorizeExistingAssociations(document, state, actor);
        return BatteryImportPlan.build(document, request, state);
    }

    void apply(BatteryImportPlan plan) {
        BatteryImportRequest.apply(plan, batteryRepository, chargeRepository, auditService);
    }

    boolean hasMissingSelectedPilot(BatteryImportRequest request) {
        BatteryImportStateHasher.LoadedState state = stateHasher.loadState();
        Set<Long> selected = new HashSet<>(request.defaultPilotIds());
        request.assignments().values().forEach(selected::addAll);
        return selected.stream().anyMatch(id -> !state.pilots().containsKey(id));
    }

    private void authorizeSelections(BatteryImportRequest request,
            BatteryImportStateHasher.LoadedState state, UserAccount actor) {
        Set<Long> selected = new HashSet<>(request.defaultPilotIds());
        request.assignments().values().forEach(selected::addAll);
        boolean admin = isAdmin(actor);
        for (Long id : selected) {
            Pilot pilot = state.pilots().get(id);
            if (pilot == null) {
                throwMissingPilot(admin);
            }
            if (!admin && !accessPolicy.canManagePilot(id)) {
                throw denied();
            }
        }
    }

    private void throwMissingPilot(boolean admin) {
        if (admin) {
            throw ApiException.badRequest("Pilot not found");
        }
        throw denied();
    }

    private void authorizeExistingAssociations(BatteryTransferDocument document,
            BatteryImportStateHasher.LoadedState state, UserAccount actor) {
        if (isAdmin(actor)) {
            return;
        }
        for (BatteryTransferDocument.BatteryRecord record : document.batteries()) {
            Battery existing = state.batteries().get(record.key());
            if (existing != null && hasUnmanagedPilot(existing)) {
                throw denied();
            }
        }
    }

    private boolean hasUnmanagedPilot(Battery existing) {
        return existing.getPilots().stream().anyMatch(pilot -> !accessPolicy.canManagePilot(pilot.getId()));
    }

    private boolean isAdmin(UserAccount actor) {
        return actor != null && actor.getRole() == UserRole.ADMIN;
    }

    private AccessDeniedException denied() {
        return new AccessDeniedException("Pilot management access is required");
    }
}
