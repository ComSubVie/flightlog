package com.flightlog.backend.flight;

import com.flightlog.backend.attachment.AttachmentRepository;
import com.flightlog.backend.audit.AuditService;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.security.AccessPolicy;
import com.flightlog.backend.user.UserAccount;
import java.util.List;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Performs preview-bound flight imports. */
@Service
public class FlightImportService {
    private final FlightImportPlanner planner;
    private final AccessPolicy access;
    private final AuditService audit;
    private final FlightImportTokenBinding tokenBinding;
    private final FlightImportCleanup cleanup;

    public FlightImportService(FlightImportPlanner planner, AccessPolicy access, AuditService audit,
            FlightImportTokenBinding tokenBinding, FlightImportCleanup cleanup) {
        this.planner = planner;
        this.access = access;
        this.audit = audit;
        this.tokenBinding = tokenBinding;
        this.cleanup = cleanup;
    }

    @Transactional(readOnly = true, isolation = Isolation.SERIALIZABLE)
    @PreAuthorize("hasAnyRole('ADMIN', 'PILOT')")
    public FlightImportPreviewResponse preview(byte[] bytes, FlightImportRequest request) {
        requireMode(request.mode());
        UserAccount actor = requireActor();
        FlightImportPlan plan = planner.plan(bytes, request.format(), request.scope(), actor);
        FlightImportCounts counts = counts(plan);
        String previewToken = tokenBinding.create(bytes, request, actor);
        return new FlightImportPreviewResponse(previewToken, request.mode(), request.scope(), counts);
    }

    @Transactional
    @PreAuthorize("hasAnyRole('ADMIN', 'PILOT')")
    public FlightImportResponse importFlights(byte[] bytes, FlightImportRequest request) {
        requireMode(request.mode());
        if (FlightImportRequest.MODE_REPLACE.equals(request.mode()) && !request.confirmReplace()) {
            throw ApiException.badRequest("Replace requires separate destructive confirmation");
        }
        if (request.previewToken() == null || request.previewToken().isBlank()) {
            throw ApiException.badRequest("previewToken is required");
        }
        UserAccount actor = requireActor();
        planner.lockFlightWrites();
        FlightImportPlan plan = planForCommit(bytes, request, actor);
        FlightImportCounts counts = counts(plan);
        for (FlightImportPlanner.PlannedFlight item : plan.rows()) {
            persist(item);
        }
        for (Flight removed : plan.removed()) {
            audit.record(EntityType.FLIGHT, removed.getId(), "FLIGHT_REMOVED", "Flight removed by scoped replacement");
            cleanup.retain(removed);
        }
        cleanup.removeAttachments(plan.removed());
        planner.remove(plan.removed());
        return new FlightImportResponse(counts);
    }

    private FlightImportPlan planForCommit(byte[] bytes, FlightImportRequest request, UserAccount actor) {
        boolean missingSelectedPilot = FlightImportRequest.MODE_REPLACE.equals(request.mode())
                && planner.hasMissingSelectedPilot(request.scope(), actor);
        if (missingSelectedPilot) {
            tokenBinding.verify(bytes, request, actor);
        }
        FlightImportPlan plan = planner.plan(bytes, request.format(), request.scope(), actor);
        if (!missingSelectedPilot) {
            tokenBinding.verify(bytes, request, actor);
        }
        return plan;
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
                item.data().takeoffLandingCount(),
                item.data().event(), item.data().mode());
        Flight saved = planner.save(created);
        audit.record(EntityType.FLIGHT, saved.getId(), "FLIGHT_RECORDED", "Flight imported");
    }

    private void correct(FlightImportPlanner.PlannedFlight item) {
        Flight existing = item.existing();
        existing.updateResources(item.pilot(), item.airfield(), item.model(), item.batteries());
        existing.setFlightDetails(item.data().takeoffAt(), item.data().durationSeconds(),
                item.data().takeoffLandingCount(),
                item.data().event(), item.data().mode());
        audit.record(EntityType.FLIGHT, existing.getId(), "FLIGHT_CORRECTED", "Flight imported");
    }

    private FlightImportCounts counts(FlightImportPlan plan) {
        int create = 0;
        int update = 0;
        int noOp = 0;
        for (FlightImportPlanner.PlannedFlight item : plan.rows()) {
            if (item.existing() == null) {
                create++;
            } else if (item.noOp()) {
                noOp++;
            } else {
                update++;
            }
        }
        return new FlightImportCounts(create, update, noOp, plan.removed().size());
    }

    private void requireMode(String mode) {
        if (!FlightImportRequest.MODE_MERGE.equals(mode) && !FlightImportRequest.MODE_REPLACE.equals(mode)) {
            throw ApiException.badRequest("mode must be merge or replace");
        }
    }

    private UserAccount requireActor() {
        UserAccount actor = access.currentUser();
        if (actor == null) {
            throw new AccessDeniedException("Authentication is required");
        }
        return actor;
    }

    @Component
    static final class FlightImportCleanup {
        private final FlightImportHistoryRetainer historyRetainer;
        private final AttachmentRepository attachmentRepository;

        FlightImportCleanup(FlightImportHistoryRetainer historyRetainer,
                AttachmentRepository attachmentRepository) {
            this.historyRetainer = historyRetainer;
            this.attachmentRepository = attachmentRepository;
        }

        void retain(Flight flight) {
            historyRetainer.retain(flight);
        }

        void removeAttachments(List<Flight> removed) {
            if (removed.isEmpty()) {
                return;
            }
            attachmentRepository.deleteByTargetTypeAndTargetIdIn(EntityType.FLIGHT,
                    removed.stream().map(Flight::getId).toList());
        }
    }

    record FlightData(String key, String pilotKey, String airfieldKey, String modelKey, List<String> batteryKeys,
            java.time.Instant takeoffAt, Integer durationSeconds, Integer takeoffLandingCount, String event,
            BatteryConnectionMode mode) {
    }
}
