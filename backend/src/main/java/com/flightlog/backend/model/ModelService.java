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

    public void lockFlightWrites() {
        modelRepository.findAllForFlightWriteLock();
    }

    @Transactional
    @PreAuthorize("hasAnyRole('PILOT', 'ADMIN')")
    public ModelResponse create(ModelRequest request) {
        accessPolicy.requirePilotManager(request.pilotId());
        validateBatteryCompatibility(request.batteryCompatibility());
        ModelMetadata.Values metadata = ModelMetadata.normalize(new ModelMetadata.Input(
                request.wingspanMm(), request.lengthMm(), request.weightGrams(), request.manufacturer(),
                request.sourceUrl(), request.notes()));
        Pilot pilot = findPilot(request.pilotId());
        AircraftModel model = modelRepository.save(new AircraftModel(pilot, request.name(), request.buildDate(),
                request.status(), request.type()));
        model.setBatteryCompatibility(request.batteryCompatibility());
        model.setMetadata(metadata);
        auditService.record(EntityType.MODEL, model.getId(), "MODEL_CREATED", "Model created");
        return ModelResponse.from(model);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public PageResponse<ModelResponse> list(int page, int size, Long pilotId) {
        Pageable pageable = PageParameters.pageable(page, size);
        var models = pilotId == null ? modelRepository.findAll(pageable)
                : modelRepository.findDistinctByPilotsId(pilotId, pageable);
        return PageResponse.from(models, ModelResponse::from);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public ModelResponse get(Long id) {
        return ModelResponse.from(findModel(id));
    }

    @Transactional
    @PreAuthorize("hasAnyRole('PILOT', 'ADMIN')")
    public ModelResponse update(Long id, ModelUpdateRequest request) {
        AircraftModel model = findModel(id);
        requireAssociatedPilotManager(model);
        validateBatteryCompatibility(request.batteryCompatibility());
        ModelMetadata.Values metadata = ModelMetadata.normalize(new ModelMetadata.Input(
                request.wingspanMm(), request.lengthMm(), request.weightGrams(), request.manufacturer(),
                request.sourceUrl(), request.notes()));
        model.update(request.name(), request.buildDate(), request.status(), request.type(),
                request.batteryCompatibility());
        model.setMetadata(metadata);
        auditService.record(EntityType.MODEL, id, "MODEL_UPDATED", "Model updated");
        return ModelResponse.from(model);
    }

    @Transactional
    @PreAuthorize("hasAnyRole('PILOT', 'ADMIN')")
    public ModelResponse changeStatus(Long id, ModelStatusRequest request) {
        AircraftModel model = findModel(id);
        requireAssociatedPilotManager(model);
        model.setStatus(request.status());
        auditService.record(EntityType.MODEL, id, "MODEL_STATUS_CHANGED", "Model status changed to " + request.status());
        return ModelResponse.from(model);
    }

    public AircraftModel findModel(Long id) {
        return modelRepository.findWithPilotsById(id).orElseThrow(() -> ApiException.notFound("Model not found"));
    }

    public AircraftModel findManageableModel(Long id) {
        AircraftModel model = findModel(id);
        requireAssociatedPilotManager(model);
        return model;
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public ModelResponse addPilot(Long modelId, Long pilotId) {
        AircraftModel model = findModel(modelId);
        Pilot pilot = findPilot(pilotId);
        if (model.addPilot(pilot)) {
            auditService.record(EntityType.MODEL, modelId, "MODEL_PILOT_ADDED",
                    "Pilot " + pilot.getId() + " associated with model");
        }
        return ModelResponse.from(model);
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public void removePilot(Long modelId, Long pilotId) {
        AircraftModel model = findModel(modelId);
        Pilot pilot = findPilot(pilotId);
        if (!model.hasPilot(pilotId)) {
            throw ApiException.notFound("Model-pilot association not found");
        }
        if (model.getPilots().size() == 1) {
            throw ApiException.conflict("A model must remain associated with at least one pilot");
        }
        model.removePilot(pilot);
        auditService.record(EntityType.MODEL, modelId, "MODEL_PILOT_REMOVED",
                "Pilot " + pilot.getId() + " association removed from model");
    }

    private void requireAssociatedPilotManager(AircraftModel model) {
        boolean canManage = model.getPilots().stream()
                .anyMatch(pilot -> accessPolicy.canManagePilot(pilot.getId()));
        if (!canManage) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Management access to an associated pilot is required");
        }
    }

    private Pilot findPilot(Long id) {
        return pilotRepository.findById(id).orElseThrow(() -> ApiException.notFound("Pilot not found"));
    }

    private void validateBatteryCompatibility(BatteryCompatibilityRequest guide) {
        if (guide == null) {
            return;
        }
        validateOrderedBound(guide.minCells(), guide.maxCells(), "cells", "batteryCompatibility.minCells");
        validateOrderedBound(guide.minCapacity(), guide.maxCapacity(), "capacity",
                "batteryCompatibility.minCapacity");
        validateOrderedBound(guide.minWeightGrams(), guide.maxWeightGrams(), "weight",
                "batteryCompatibility.minWeightGrams");
    }

    private void validateOrderedBound(java.math.BigDecimal minimum, java.math.BigDecimal maximum, String label,
            String field) {
        if (minimum != null && maximum != null && minimum.compareTo(maximum) > 0) {
            throw ApiException.badRequest("Minimum " + label + " must not exceed maximum " + label,
                    field, "Must not exceed maximum " + label);
        }
    }
}