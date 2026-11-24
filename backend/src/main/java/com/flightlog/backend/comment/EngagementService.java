package com.flightlog.backend.comment;

import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.audit.AuditEntryRepository;
import com.flightlog.backend.audit.AuditResponse;
import com.flightlog.backend.audit.AuditService;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.common.web.PageParameters;
import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.maintenance.MaintenanceEntry;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.pilot.Pilot;
import jakarta.persistence.EntityManager;
import com.flightlog.backend.security.AccessPolicy;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EngagementService {
    private static final Map<String, EntityType> TARGET_NAMES = Map.of(
            "pilots", EntityType.PILOT,
            "models", EntityType.MODEL,
            "airfields", EntityType.AIRFIELD,
            "flights", EntityType.FLIGHT,
            "batteries", EntityType.BATTERY,
            "maintenance", EntityType.MAINTENANCE);
    private static final Map<EntityType, Class<?>> TARGET_TYPES = Map.of(
            EntityType.PILOT, Pilot.class,
            EntityType.MODEL, AircraftModel.class,
            EntityType.AIRFIELD, Airfield.class,
            EntityType.FLIGHT, Flight.class,
            EntityType.BATTERY, Battery.class,
            EntityType.MAINTENANCE, MaintenanceEntry.class);

    private final CommentRepository commentRepository;
    private final AuditEntryRepository auditRepository;
    private final EntityManager entityManager;
    private final AccessPolicy accessPolicy;
    private final AuditService auditService;

    public EngagementService(CommentRepository commentRepository, AuditEntryRepository auditRepository,
            EntityManager entityManager, AccessPolicy accessPolicy, AuditService auditService) {
        this.commentRepository = commentRepository;
        this.auditRepository = auditRepository;
        this.entityManager = entityManager;
        this.accessPolicy = accessPolicy;
        this.auditService = auditService;
    }

    @Transactional
    @PreAuthorize("isAuthenticated()")
    public CommentResponse addComment(String target, Long targetId, CommentRequest request) {
        EntityType type = parseType(target);
        requireTarget(type, targetId);
        String username = accessPolicy.currentUser().getUsername();
        Comment comment = commentRepository.save(new Comment(type, targetId, username, request.text(), Instant.now()));
        auditService.record(type, targetId, "COMMENT_ADDED", "Comment added by " + username);
        return CommentResponse.from(comment);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public PageResponse<CommentResponse> comments(String target, Long targetId, int page, int size) {
        EntityType type = parseType(target);
        Object targetEntity = requireTarget(type, targetId);
        Pageable pageable = PageParameters.pageable(page, size);
        if (targetEntity instanceof Flight flight) {
            return PageResponse.from(commentRepository.findForFlightTarget(
                    type, targetId, flight.getTransferKey(), pageable), CommentResponse::from);
        }
        return PageResponse.from(commentRepository.findByEntityTypeAndEntityId(type, targetId, pageable),
                CommentResponse::from);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public PageResponse<AuditResponse> audit(String target, Long targetId, int page, int size) {
        EntityType type = parseType(target);
        Object targetEntity = requireTarget(type, targetId);
        Pageable pageable = PageParameters.pageable(page, size);
        if (targetEntity instanceof Flight flight) {
            return PageResponse.from(auditRepository.findForFlightTarget(
                    type, targetId, flight.getTransferKey(), pageable), AuditResponse::from);
        }
        return PageResponse.from(auditRepository.findByEntityTypeAndEntityId(type, targetId, pageable),
                AuditResponse::from);
    }

    private EntityType parseType(String value) {
        EntityType type = TARGET_NAMES.get(value.toLowerCase(Locale.ROOT));
        if (type == null) {
            throw ApiException.badRequest("Unsupported entity type");
        }
        return type;
    }

    private Object requireTarget(EntityType type, Long id) {
        Class<?> targetClass = TARGET_TYPES.get(type);
        Object target = targetClass == null ? null : entityManager.find(targetClass, id);
        if (target == null) {
            throw ApiException.notFound("Target entity not found");
        }
        if (target instanceof Airfield airfield && !accessPolicy.canReadAirfield(airfield)) {
            throw ApiException.notFound("Target entity not found");
        }
        return target;
    }
}