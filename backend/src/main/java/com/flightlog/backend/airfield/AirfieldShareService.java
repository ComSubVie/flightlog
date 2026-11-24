package com.flightlog.backend.airfield;

import com.flightlog.backend.audit.AuditService;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.common.web.PageParameters;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.security.AccessPolicy;
import java.util.Comparator;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AirfieldShareService {
    private final AirfieldRepository airfieldRepository;
    private final PilotRepository pilotRepository;
    private final AccessPolicy accessPolicy;
    private final AuditService auditService;

    public AirfieldShareService(AirfieldRepository airfieldRepository, PilotRepository pilotRepository,
            AccessPolicy accessPolicy, AuditService auditService) {
        this.airfieldRepository = airfieldRepository;
        this.pilotRepository = pilotRepository;
        this.accessPolicy = accessPolicy;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public PageResponse<AirfieldShareResponse> list(Long id, int page, int size) {
        Airfield field = find(id);
        requireReadable(field);
        requireManager(field);
        var pageable = PageParameters.pageable(page, size);
        var all = field.getSharedPilots().stream().sorted(Comparator.comparing(Pilot::getId)).toList();
        int from = (int) Math.min(pageable.getOffset(), all.size());
        int to = Math.min(from + size, all.size());
        int pages = (int) Math.ceil((double) all.size() / size);
        return new PageResponse<>(all.subList(from, to).stream().map(AirfieldShareResponse::from).toList(),
                page, size, all.size(), pages);
    }

    @Transactional
    @PreAuthorize("isAuthenticated()")
    public AirfieldShareResponse add(Long id, AirfieldShareRequest request) {
        Airfield field = find(id);
        requireReadable(field);
        requireManager(field);
        if (request.pilotId() == null) {
            throw ApiException.badRequest("pilotId must not be null");
        }
        Pilot pilot = pilotRepository.findById(request.pilotId())
                .orElseThrow(() -> ApiException.notFound("Pilot profile not found"));
        if (field.addShare(pilot)) {
            auditService.record(EntityType.AIRFIELD, id, "AIRFIELD_SHARE_GRANTED", "Airfield share granted");
        }
        return AirfieldShareResponse.from(pilot);
    }

    @Transactional
    @PreAuthorize("isAuthenticated()")
    public void remove(Long id, Long pilotId) {
        Airfield field = find(id);
        requireReadable(field);
        requireManager(field);
        if (!field.removeShare(pilotId)) {
            throw ApiException.notFound("Airfield share not found");
        }
        auditService.record(EntityType.AIRFIELD, id, "AIRFIELD_SHARE_REVOKED", "Airfield share revoked");
    }

    private Airfield find(Long id) {
        return airfieldRepository.findById(id).orElseThrow(() -> ApiException.notFound("Airfield not found"));
    }

    private void requireManager(Airfield field) {
        if (!accessPolicy.canManageAirfield(field)) {
            throw new AccessDeniedException("Airfield share management access is required");
        }
    }

    private void requireReadable(Airfield field) {
        if (!accessPolicy.canReadAirfield(field)) {
            // Deliberately conceal private or otherwise inaccessible resources.
            throw new ApiException(org.springframework.http.HttpStatus.NOT_FOUND, "Airfield not found");
        }
    }
}
