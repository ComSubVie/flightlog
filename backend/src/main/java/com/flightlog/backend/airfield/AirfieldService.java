package com.flightlog.backend.airfield;

import com.flightlog.backend.audit.AuditService;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.common.web.PageParameters;
import com.flightlog.backend.common.web.PageResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AirfieldService {
    private final AirfieldRepository airfieldRepository;
    private final AuditService auditService;

    public AirfieldService(AirfieldRepository airfieldRepository, AuditService auditService) {
        this.airfieldRepository = airfieldRepository;
        this.auditService = auditService;
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public AirfieldResponse create(AirfieldRequest request) {
        Airfield airfield = airfieldRepository.save(
            new Airfield(request.name(), request.latitude(), request.longitude()));
        auditService.record(EntityType.AIRFIELD, airfield.getId(), "AIRFIELD_CREATED", "Airfield created");
        return AirfieldResponse.from(airfield);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public PageResponse<AirfieldResponse> list(int page, int size) {
        Pageable pageable = PageParameters.pageable(page, size);
        return PageResponse.from(airfieldRepository.findAll(pageable), AirfieldResponse::from);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public AirfieldResponse get(Long id) {
        return AirfieldResponse.from(findAirfield(id));
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public AirfieldResponse update(Long id, AirfieldRequest request) {
        Airfield airfield = findAirfield(id);
        airfield.update(request.name(), request.latitude(), request.longitude());
        auditService.record(EntityType.AIRFIELD, id, "AIRFIELD_UPDATED", "Airfield updated");
        return AirfieldResponse.from(airfield);
    }

    private Airfield findAirfield(Long id) {
        return airfieldRepository.findById(id).orElseThrow(() -> ApiException.notFound("Airfield not found"));
    }
}