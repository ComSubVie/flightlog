package com.flightlog.backend.model;

import com.flightlog.backend.audit.AuditService;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.common.web.PageParameters;
import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.flight.FlightRepository;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.security.AccessPolicy;
import java.math.BigDecimal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ModelService {
    private final AircraftModelRepository modelRepository;
    private final PilotRepository pilotRepository;
    private final FlightRepository flightRepository;
    private final AccessPolicy accessPolicy;
    private final AuditService auditService;

    public ModelService(AircraftModelRepository modelRepository, PilotRepository pilotRepository,
            FlightRepository flightRepository, AccessPolicy accessPolicy, AuditService auditService) {
        this.modelRepository = modelRepository;
        this.pilotRepository = pilotRepository;
        this.flightRepository = flightRepository;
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
        var metadata = ModelMetadata.normalize(new ModelMetadata.Input(
                request.wingspanMm(), request.lengthMm(), request.weightGrams(), request.manufacturer(),
                request.sourceUrl(), request.notes()));
        var pilot = pilotRepository.findById(request.pilotId())
                .orElseThrow(() -> ApiException.notFound("Pilot not found"));
        AircraftModel model = modelRepository.save(new AircraftModel(pilot, request.name(), request.buildDate(),
                request.status(), request.type()));
        model.setBatteryCompatibility(request.batteryCompatibility());
        model.setMetadata(metadata);
        auditService.record(EntityType.MODEL, model.getId(), "MODEL_CREATED", "Model created");
        return toResponse(model);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public PageResponse<ModelResponse> list(int page, int size, ModelListFilterValues query) {
        PageParameters.pageable(page, size);
        ModelFilters filters = ModelFilters.parse(query);
        var sortRequest = ModelListSort.parse(query.sort(), query.order());
        var matches = modelRepository.findAllOrderedWithPilots().stream()
                .filter(filters::matches)
                .toList();
        var slice = pageSlice(matches.size(), page, size);
        if (sortRequest.active()) {
            var sortedIds = matches.stream().map(AircraftModel::getId).toList();
            var metrics = ModelListSort.metrics(sortedIds.isEmpty() ? null
                    : flightRepository.summarizeFlightsByModelIds(sortedIds));
            matches = ModelListSort.sort(matches, metrics, sortRequest);
        }
        var pageModels = matches.subList(slice.fromIndex(), slice.toIndex());
        var ids = pageModels.stream().map(AircraftModel::getId).toList();
        var totals = ids.isEmpty() ? null : flightRepository.summarizeFlightsByModelIds(ids);
        var content = pageModels.stream()
                .map(model -> {
                    var row = totals == null ? null : totals.stream()
                            .filter(candidate -> ((Long) candidate[0]).longValue() == model.getId())
                            .findFirst().orElse(null);
                    return row == null
                            ? ModelResponse.from(model, 0, 0)
                            : ModelResponse.from(model, ((Long) row[1]).longValue(),
                                    ((Long) row[2]).longValue());
                })
                .toList();
        return new PageResponse<>(content, page, size, slice.totalElements(), slice.totalPages());
    }

    private static PageSlice pageSlice(int totalElements, int page, int size) {
        int totalPages = (int) ((totalElements + (long) size - 1) / size);
        long offset = (long) page * size;
        int fromIndex = offset > totalElements ? totalElements : (int) offset;
        long upper = offset + size;
        int toIndex = upper > totalElements ? totalElements : (int) upper;
        return new PageSlice(totalElements, totalPages, fromIndex, toIndex);
    }

    private record PageSlice(int totalElements, int totalPages, int fromIndex, int toIndex) {
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public ModelResponse get(Long id) {
        return toResponse(findModel(id));
    }

    @Transactional
    @PreAuthorize("hasAnyRole('PILOT', 'ADMIN')")
    public ModelResponse update(Long id, ModelUpdateRequest request) {
        AircraftModel model = findModel(id);
        requireAssociatedPilotManager(model);
        validateBatteryCompatibility(request.batteryCompatibility());
        var metadata = ModelMetadata.normalize(new ModelMetadata.Input(
                request.wingspanMm(), request.lengthMm(), request.weightGrams(), request.manufacturer(),
                request.sourceUrl(), request.notes()));
        model.update(request.name(), request.buildDate(), request.status(), request.type(),
                request.batteryCompatibility());
        model.setMetadata(metadata);
        auditService.record(EntityType.MODEL, id, "MODEL_UPDATED", "Model updated");
        return toResponse(model);
    }

    @Transactional
    @PreAuthorize("hasAnyRole('PILOT', 'ADMIN')")
    public ModelResponse changeStatus(Long id, ModelStatusRequest request) {
        AircraftModel model = findModel(id);
        requireAssociatedPilotManager(model);
        model.setStatus(request.status());
        auditService.record(EntityType.MODEL, id, "MODEL_STATUS_CHANGED", "Model status changed to " + request.status());
        return toResponse(model);
    }

    ModelResponse toResponse(AircraftModel model) {
        var totals = flightRepository.summarizeFlightsByModelId(model.getId());
        if (totals.isEmpty()) {
            return ModelResponse.from(model, 0, 0);
        }
        var row = totals.get(0);
        return ModelResponse.from(model, ((Long) row[0]).longValue(), ((Long) row[1]).longValue());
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
        var pilot = pilotRepository.findById(pilotId)
                .orElseThrow(() -> ApiException.notFound("Pilot not found"));
        if (model.addPilot(pilot)) {
            auditService.record(EntityType.MODEL, modelId, "MODEL_PILOT_ADDED",
                    "Pilot " + pilot.getId() + " associated with model");
        }
        return toResponse(model);
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public void removePilot(Long modelId, Long pilotId) {
        AircraftModel model = findModel(modelId);
        var pilot = pilotRepository.findById(pilotId)
                .orElseThrow(() -> ApiException.notFound("Pilot not found"));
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
            throw ModelListSort.accessDenied("Management access to an associated pilot is required");
        }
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

    private void validateOrderedBound(BigDecimal minimum, BigDecimal maximum, String label, String field) {
        if (minimum != null && maximum != null && minimum.compareTo(maximum) > 0) {
            throw ApiException.badRequest("Minimum " + label + " must not exceed maximum " + label,
                    field, "Must not exceed maximum " + label);
        }
    }

    public record ModelListFilterValues(Long pilotId, String name, String type, String status, String minSizeMm,
            String maxSizeMm, String minWeightGrams, String maxWeightGrams, String sort, String order) {
    }

    private record ModelFilters(Long pilotId, String name, String type, String status,
            int minSizeMm, int maxSizeMm, BigDecimal minWeightGrams, BigDecimal maxWeightGrams) {
        private static final int SIZE_DIGIT_LIMIT = 10;

        static ModelFilters parse(ModelListFilterValues query) {
            String name = blankToNull(query.name());
            String type = parseType(query.type());
            String status = parseStatus(query.status());
            int minSize = parseSizeMm(query.minSizeMm(), "minSizeMm");
            int maxSize = parseSizeMm(query.maxSizeMm(), "maxSizeMm");
            BigDecimal minWeight = parseWeightGrams(query.minWeightGrams(), "minWeightGrams");
            BigDecimal maxWeight = parseWeightGrams(query.maxWeightGrams(), "maxWeightGrams");
            requireOrderedSize(minSize, maxSize);
            requireOrderedWeight(minWeight, maxWeight);
            return new ModelFilters(query.pilotId(), name, type, status, minSize, maxSize, minWeight, maxWeight);
        }

        private static String parseType(String raw) {
            if (raw == null) {
                return null;
            }
            return switch (raw) {
                case "PLANE", "HELICOPTER", "DRONE", "OTHER" -> raw;
                default -> throw ApiException.badRequest("Model type must be PLANE, HELICOPTER, DRONE, or OTHER",
                        "type", "Must be a valid model type");
            };
        }

        private static String parseStatus(String raw) {
            if (raw == null) {
                return null;
            }
            return switch (raw) {
                case "BUILDING", "READY", "MAINTENANCE_NEEDED", "CRASHED", "RETIRED" -> raw;
                default -> throw ApiException.badRequest("Model status must be BUILDING, READY, MAINTENANCE_NEEDED, "
                        + "CRASHED, or RETIRED", "status", "Must be a valid model status");
            };
        }

        private static int parseSizeMm(String raw, String field) {
            String trimmed = blankToNull(raw);
            if (trimmed == null) {
                return 0;
            }
            return parseRequiredSizeMm(trimmed, field);
        }

        private static int parseRequiredSizeMm(String trimmed, String field) {
            if (!trimmed.matches("[+-]?[0-9]+") || tooLongSize(trimmed)) {
                throw invalidSize(field);
            }
            long value = Long.parseLong(trimmed);
            if (value < 1 || value > ModelMetadata.MILLIMETRE_MAX) {
                throw invalidSize(field);
            }
            return (int) value;
        }

        private static boolean tooLongSize(String trimmed) {
            int start = trimmed.startsWith("+") || trimmed.startsWith("-") ? 1 : 0;
            return trimmed.length() - start > SIZE_DIGIT_LIMIT;
        }

        private static ApiException invalidSize(String field) {
            return ApiException.badRequest("Size bounds must be whole millimetres from 1 through "
                    + ModelMetadata.MILLIMETRE_MAX, field,
                    "Must be a whole number from 1 through " + ModelMetadata.MILLIMETRE_MAX);
        }

        private static BigDecimal parseWeightGrams(String raw, String field) {
            String trimmed = blankToNull(raw);
            if (trimmed == null) {
                return null;
            }
            if (!trimmed.matches("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?")) {
                throw invalidWeight(field);
            }
            BigDecimal value;
            try {
                value = new BigDecimal(trimmed);
            } catch (NumberFormatException exception) {
                throw invalidWeight(field);
            }
            if (value.signum() <= 0) {
                throw invalidWeight(field);
            }
            return value;
        }

        private static ApiException invalidWeight(String field) {
            return ApiException.badRequest("Weight bounds must be positive decimals", field,
                    "Must be a positive decimal");
        }

        private static void requireOrderedSize(int minimum, int maximum) {
            if (minimum != 0 && maximum != 0 && minimum > maximum) {
                throw ApiException.badRequest("Minimum size must not exceed maximum size",
                        "minSizeMm", "Must not exceed maximum size");
            }
        }

        private static void requireOrderedWeight(BigDecimal minimum, BigDecimal maximum) {
            if (minimum != null && maximum != null && minimum.compareTo(maximum) > 0) {
                throw ApiException.badRequest("Minimum weight must not exceed maximum weight",
                        "minWeightGrams", "Must not exceed maximum weight");
            }
        }

        private static String blankToNull(String value) {
            if (value == null) {
                return null;
            }
            String trimmed = value.trim();
            return trimmed.isEmpty() ? null : trimmed;
        }

        private boolean matches(AircraftModel model) {
            return matchesIdentity(model) && matchesValues(model);
        }

        private boolean matchesIdentity(AircraftModel model) {
            return matchesAssociation(model) && matchesName(model) && matchesType(model);
        }

        private boolean matchesValues(AircraftModel model) {
            return matchesStatus(model) && matchesSize(model) && matchesWeight(model);
        }

        private boolean matchesAssociation(AircraftModel model) {
            return pilotId == null || model.hasPilot(pilotId);
        }

        private boolean matchesName(AircraftModel model) {
            return name == null || containsIgnoreCase(model.getName(), name);
        }

        private static boolean containsIgnoreCase(String value, String needle) {
            int maximum = value.length() - needle.length();
            for (int index = 0; index <= maximum; index++) {
                if (value.regionMatches(true, index, needle, 0, needle.length())) {
                    return true;
                }
            }
            return false;
        }

        private boolean matchesType(AircraftModel model) {
            return type == null || model.getType().name().equals(type);
        }

        private boolean matchesStatus(AircraftModel model) {
            return status == null || model.getStatus().name().equals(status);
        }

        private boolean matchesSize(AircraftModel model) {
            if (minSizeMm == 0 && maxSizeMm == 0) {
                return true;
            }
            var size = model.getWingspanMm();
            return size != null && (minSizeMm == 0 || size >= minSizeMm)
                    && (maxSizeMm == 0 || size <= maxSizeMm);
        }

        private boolean matchesWeight(AircraftModel model) {
            if (minWeightGrams == null && maxWeightGrams == null) {
                return true;
            }
            BigDecimal weight = model.getWeightGrams();
            return weight != null && (minWeightGrams == null || weight.compareTo(minWeightGrams) >= 0)
                    && (maxWeightGrams == null || weight.compareTo(maxWeightGrams) <= 0);
        }
    }
}