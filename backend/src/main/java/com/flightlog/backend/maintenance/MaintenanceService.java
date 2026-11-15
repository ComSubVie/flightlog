package com.flightlog.backend.maintenance;

import com.flightlog.backend.audit.AuditService;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.common.web.PageParameters;
import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.model.ModelService;
import com.flightlog.backend.security.AccessPolicy;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MaintenanceService {
    private final MaintenanceRepository maintenanceRepository;
    private final ModelService modelService;
    private final AccessPolicy accessPolicy;
    private final AuditService auditService;

    public MaintenanceService(MaintenanceRepository maintenanceRepository, ModelService modelService,
            AccessPolicy accessPolicy, AuditService auditService) {
        this.maintenanceRepository = maintenanceRepository;
        this.modelService = modelService;
        this.accessPolicy = accessPolicy;
        this.auditService = auditService;
    }

    @Transactional
    @PreAuthorize("hasAnyRole('PILOT', 'ADMIN')")
    public MaintenanceResponse create(Long modelId, MaintenanceRequest request) {
        AircraftModel model = modelService.findModel(modelId);
        if (model.getPilots().stream().noneMatch(pilot -> accessPolicy.canManagePilot(pilot.getId()))) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Management access to an associated pilot is required");
        }
        MaintenanceEntry entry = maintenanceRepository.save(new MaintenanceEntry(model, request.date(),
                request.testEntry()));
        auditService.record(EntityType.MAINTENANCE, entry.getId(), "MAINTENANCE_RECORDED", "Maintenance recorded");
        return MaintenanceResponse.from(entry);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public PageResponse<MaintenanceResponse> list(Long modelId, int page, int size) {
        modelService.findModel(modelId);
        Pageable pageable = PageParameters.pageable(page, size);
        return PageResponse.from(maintenanceRepository.findByModelId(modelId, pageable), MaintenanceResponse::from);
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public MaintenanceResponse correct(Long id, MaintenanceRequest request) {
        MaintenanceEntry entry = maintenanceRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Maintenance entry not found"));
        entry.correct(entry.getModel(), request.date(), request.testEntry());
        auditService.record(EntityType.MAINTENANCE, id, "MAINTENANCE_CORRECTED",
                "Maintenance entry corrected by administrator");
        return MaintenanceResponse.from(entry);
    }
}