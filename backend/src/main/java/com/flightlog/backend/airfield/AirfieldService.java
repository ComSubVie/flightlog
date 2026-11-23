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
        AirfieldMetadata.Values metadata = metadata(request, false, null);
        Airfield airfield = airfieldRepository.save(
            new Airfield(request.name(), request.latitude(), request.longitude(), metadata));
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
        AirfieldMetadata.Values metadata = metadata(request, true, airfield);
        airfield.update(request.name(), request.latitude(), request.longitude(), metadata);
        auditService.record(EntityType.AIRFIELD, id, "AIRFIELD_UPDATED", "Airfield updated");
        return AirfieldResponse.from(airfield);
    }

    private Airfield findAirfield(Long id) {
        return airfieldRepository.findById(id).orElseThrow(() -> ApiException.notFound("Airfield not found"));
    }

    private AirfieldMetadata.Values metadata(AirfieldRequest request, boolean preserveOmitted, Airfield existing) {
        return new AirfieldMetadata.Values(
                elevation(request, preserveOmitted, existing),
                types(request, preserveOmitted, existing),
                website(request, preserveOmitted, existing),
                madbId(request, preserveOmitted, existing));
    }

    private Double elevation(AirfieldRequest request, boolean preserveOmitted, Airfield existing) {
        if (request.elevationMetersPresent()) {
            return AirfieldMetadata.validateElevation(request.elevationMeters());
        }
        return preserveOmitted ? existing.getElevationMeters() : null;
    }

    private java.util.Set<AirfieldType> types(
            AirfieldRequest request, boolean preserveOmitted, Airfield existing) {
        if (request.typesPresent()) {
            return AirfieldMetadata.normalizeTypes(request.types());
        }
        return preserveOmitted ? existing.getTypes() : java.util.Set.of();
    }

    private String website(AirfieldRequest request, boolean preserveOmitted, Airfield existing) {
        if (request.websiteUrlPresent()) {
            return AirfieldMetadata.normalizeWebsiteUrl(request.websiteUrl());
        }
        return preserveOmitted ? existing.getWebsiteUrl() : null;
    }

    private String madbId(AirfieldRequest request, boolean preserveOmitted, Airfield existing) {
        if (request.madbIdPresent()) {
            return AirfieldMetadata.normalizeMadbId(request.madbId());
        }
        return preserveOmitted ? existing.getMadbId() : null;
    }
}