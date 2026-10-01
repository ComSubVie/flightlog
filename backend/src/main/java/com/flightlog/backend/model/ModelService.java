package com.flightlog.backend.model;

import com.flightlog.backend.audit.AuditService;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.common.web.PageParameters;
import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.security.AccessPolicy;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ModelService {
    private final AircraftModelRepository modelRepository;
    private final PilotRepository pilotRepository;
    private final AccessPolicy accessPolicy;
    private final AuditService auditService;

    public ModelService(AircraftModelRepository modelRepository, PilotRepository pilotRepository,
            AccessPolicy accessPolicy, AuditService auditService) {
        this.modelRepository = modelRepository;
        this.pilotRepository = pilotRepository;
        this.accessPolicy = accessPolicy;
        this.auditService = auditService;
    }

    @Transactional
    @PreAuthorize("hasAnyRole('PILOT', 'ADMIN')")
    public ModelResponse create(ModelRequest request) {
        accessPolicy.requirePilotManager(request.pilotId());
        Pilot pilot = findPilot(request.pilotId());
        AircraftModel model = modelRepository.save(new AircraftModel(pilot, request.name(), request.buildDate(),
                request.status(), request.type()));
        auditService.record(EntityType.MODEL, model.getId(), "MODEL_CREATED", "Model created");
        return ModelResponse.from(model);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public PageResponse<ModelResponse> list(int page, int size) {
        Pageable pageable = PageParameters.pageable(page, size);
        return PageResponse.from(modelRepository.findAll(pageable), ModelResponse::from);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public ModelResponse get(Long id) {
        return ModelResponse.from(findModel(id));
    }

    @Transactional
    @PreAuthorize("hasAnyRole('PILOT', 'ADMIN')")
    public ModelResponse update(Long id, ModelRequest request) {
        AircraftModel model = findModel(id);
        accessPolicy.requirePilotManager(model.getPilot().getId());
        if (!model.getPilot().getId().equals(request.pilotId())) {
            throw ApiException.badRequest("A model cannot be reassigned to another pilot");
        }
        model.update(request.name(), request.buildDate(), request.status(), request.type());
        auditService.record(EntityType.MODEL, id, "MODEL_UPDATED", "Model updated");
        return ModelResponse.from(model);
    }

    @Transactional
    @PreAuthorize("hasAnyRole('PILOT', 'ADMIN')")
    public ModelResponse changeStatus(Long id, ModelStatusRequest request) {
        AircraftModel model = findModel(id);
        accessPolicy.requirePilotManager(model.getPilot().getId());
        model.setStatus(request.status());
        auditService.record(EntityType.MODEL, id, "MODEL_STATUS_CHANGED", "Model status changed to " + request.status());
        return ModelResponse.from(model);
    }

    public AircraftModel findModel(Long id) {
        return modelRepository.findWithPilotById(id).orElseThrow(() -> ApiException.notFound("Model not found"));
    }

    public AircraftModel findManageableModel(Long id) {
        AircraftModel model = findModel(id);
        accessPolicy.requirePilotManager(model.getPilot().getId());
        return model;
    }

    private Pilot findPilot(Long id) {
        return pilotRepository.findById(id).orElseThrow(() -> ApiException.notFound("Pilot not found"));
    }
}