package com.flightlog.backend.flight;

import com.flightlog.backend.audit.AuditService;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.datatransfer.LegacyPreviewTokens;
import com.flightlog.backend.security.AccessPolicy;
import com.flightlog.backend.user.UserAccount;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Performs merge-only, preview-bound flight imports. */
@Service
public class FlightImportService {
    private final FlightImportPlanner planner;
    private final FlightImportStateHasher stateHasher;
    private final AccessPolicy access;
    private final AuditService audit;
    private final LegacyPreviewTokens tokens;

    public FlightImportService(FlightImportPlanner planner, FlightImportStateHasher stateHasher,
            AccessPolicy access, AuditService audit, LegacyPreviewTokens tokens) {
        this.planner = planner;
        this.stateHasher = stateHasher;
        this.access = access;
        this.audit = audit;
        this.tokens = tokens;
    }

    @Transactional(readOnly = true, isolation = Isolation.SERIALIZABLE)
    @PreAuthorize("hasAnyRole('ADMIN', 'PILOT')")
    public FlightImportPreviewResponse preview(byte[] bytes, String format, String mode) {
        requireMergeMode(mode);
        UserAccount actor = requireActor();
        List<FlightImportPlanner.PlannedFlight> plan = planner.plan(bytes, format, actor);
        FlightImportCounts counts = counts(plan);
        String previewToken = tokens.create(actor, digestFile(bytes, format), stateHasher.digest());
        return new FlightImportPreviewResponse(previewToken, counts);
    }

    @Transactional(isolation = Isolation.SERIALIZABLE)
    @PreAuthorize("hasAnyRole('ADMIN', 'PILOT')")
    public FlightImportResponse importFlights(byte[] bytes, String format, String mode, String previewToken) {
        requireMergeMode(mode);
        UserAccount actor = requireActor();
        List<FlightImportPlanner.PlannedFlight> plan = planner.plan(bytes, format, actor);
        tokens.verify(previewToken, actor, digestFile(bytes, format), stateHasher.digest(), "merge");
        FlightImportCounts counts = counts(plan);
        for (FlightImportPlanner.PlannedFlight item : plan) {
            persist(item);
        }
        return new FlightImportResponse(counts);
    }

    private void persist(FlightImportPlanner.PlannedFlight item) {
        if (item.existing() == null) {
            record(item);
        } else if (!item.noOp()) {
            correct(item);
        }
    }

    private void record(FlightImportPlanner.PlannedFlight item) {
        Flight created = new Flight(item.pilot(), item.airfield(), item.model(), item.batteries());
        created.setTransferKey(item.data().key());
        created.setFlightDetails(item.data().takeoffAt(), item.data().durationSeconds(),
                item.data().event(), item.data().mode());
        Flight saved = planner.save(created);
        audit.record(EntityType.FLIGHT, saved.getId(), "FLIGHT_RECORDED", "Flight imported");
    }

    private void correct(FlightImportPlanner.PlannedFlight item) {
        Flight existing = item.existing();
        existing.updateResources(item.pilot(), item.airfield(), item.model(), item.batteries());
        existing.setFlightDetails(item.data().takeoffAt(), item.data().durationSeconds(),
                item.data().event(), item.data().mode());
        audit.record(EntityType.FLIGHT, existing.getId(), "FLIGHT_CORRECTED", "Flight imported");
    }

    private FlightImportCounts counts(List<FlightImportPlanner.PlannedFlight> plan) {
        int create = 0;
        int update = 0;
        int noOp = 0;
        for (FlightImportPlanner.PlannedFlight item : plan) {
            if (item.existing() == null) {
                create++;
            } else if (item.noOp()) {
                noOp++;
            } else {
                update++;
            }
        }
        return new FlightImportCounts(create, update, noOp);
    }

    private String digestFile(byte[] bytes, String format) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(format.getBytes(StandardCharsets.UTF_8));
            digest.update((byte) 0);
            return java.util.HexFormat.of().formatHex(digest.digest(bytes));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private void requireMergeMode(String mode) {
        if (!"merge".equals(mode)) {
            throw ApiException.badRequest("Only mode=merge is supported");
        }
    }

    private UserAccount requireActor() {
        UserAccount actor = access.currentUser();
        if (actor == null) {
            throw new AccessDeniedException("Authentication is required");
        }
        return actor;
    }

    record FlightData(String key, String pilotKey, String airfieldKey, String modelKey, List<String> batteryKeys,
            java.time.Instant takeoffAt, Integer durationSeconds, String event, BatteryConnectionMode mode) {
    }
}
