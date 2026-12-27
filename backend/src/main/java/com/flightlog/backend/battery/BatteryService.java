package com.flightlog.backend.battery;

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
import tools.jackson.databind.JsonNode;

@Service
public class BatteryService {
    private final BatteryRepository batteryRepository;
    private final ChargeRepository chargeRepository;
    private final PilotRepository pilotRepository;
    private final AccessPolicy accessPolicy;
    private final AuditService auditService;

    public BatteryService(BatteryRepository batteryRepository, ChargeRepository chargeRepository,
            PilotRepository pilotRepository, AccessPolicy accessPolicy, AuditService auditService) {
        this.batteryRepository = batteryRepository;
        this.chargeRepository = chargeRepository;
        this.pilotRepository = pilotRepository;
        this.accessPolicy = accessPolicy;
        this.auditService = auditService;
    }

    @Transactional
    @PreAuthorize("hasAnyRole('PILOT', 'ADMIN')")
    public BatteryResponse create(BatteryRequest request) {
        accessPolicy.requirePilotManager(request.pilotId());
        Pilot pilot = pilotRepository.findById(request.pilotId())
                .orElseThrow(() -> ApiException.notFound("Pilot not found"));
        Battery battery = new Battery(pilot, request.name(), request.cellCount(), request.capacity(), request.cRating());
        battery.setPurchaseDate(request.purchaseDate());
        battery.setWeightGrams(request.weightGrams());
        battery.setMetadata(normalizeText(request.manufacturer()), normalizeText(request.batteryType()),
                request.chargeCRating(), request.maxDischargeCRating());
        applyCycles(battery, request.cycles());
        battery = batteryRepository.save(battery);
        BatteryHealthRecalculator.recalculate(batteryRepository, chargeRepository, battery.getId());
        auditService.record(EntityType.BATTERY, battery.getId(), "BATTERY_CREATED", "Battery created");
        return BatteryResponse.from(battery);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public PageResponse<BatteryResponse> list(int page, int size, String name, String sort, String order) {
        Pageable pageable = PageParameters.pageable(page, size);
        var sortRequest = BatteryListSort.parse(sort, order);
        String trimmedName = name == null ? "" : name.trim();
        if (!sortRequest.active()) {
            var result = trimmedName.isEmpty()
                    ? batteryRepository.findAll(pageable)
                    : batteryRepository.findByNameContainingIgnoreCase(trimmedName, pageable);
            return PageResponse.from(result, BatteryResponse::from);
        }
        var matching = trimmedName.isEmpty()
                ? batteryRepository.findAll()
                : batteryRepository.findByNameContainingIgnoreCase(trimmedName);
        var ordered = BatteryListSort.sort(matching, sortRequest);
        int totalElements = ordered.size();
        int pageSize = pageable.getPageSize();
        int totalPages = (totalElements + pageSize - 1) / pageSize;
        long offset = (long) pageable.getPageNumber() * pageSize;
        int fromIndex = offset > totalElements ? totalElements : (int) offset;
        long upper = offset + pageSize;
        int toIndex = upper > totalElements ? totalElements : (int) upper;
        var content = ordered.subList(fromIndex, toIndex).stream().map(BatteryResponse::from).toList();
        return new PageResponse<>(content, pageable.getPageNumber(), pageSize, totalElements, totalPages);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public BatteryResponse get(Long id) {
        return BatteryResponse.from(findBattery(id));
    }

    @Transactional
    @PreAuthorize("hasAnyRole('PILOT', 'ADMIN')")
    public BatteryResponse update(Long id, BatteryUpdateRequest request) {
        Battery battery = findBattery(id);
        requireAssociatedPilotManager(battery);
        var previousCapacity = battery.getCapacity();
        battery.update(request.name(), request.cellCount(), request.capacity(), request.cRating());
        battery.setPurchaseDate(request.purchaseDate());
        battery.setWeightGrams(request.weightGrams());
        battery.setMetadata(normalizeText(request.manufacturer()), normalizeText(request.batteryType()),
                request.chargeCRating(), request.maxDischargeCRating());
        applyCycles(battery, request.cycles());
        if (previousCapacity == null || previousCapacity.compareTo(request.capacity()) != 0) {
            BatteryHealthRecalculator.recalculate(batteryRepository, chargeRepository, id);
        }
        auditService.record(EntityType.BATTERY, id, "BATTERY_UPDATED", "Battery updated");
        return BatteryResponse.from(battery);
    }

    @Transactional
    @PreAuthorize("hasAnyRole('PILOT', 'ADMIN')")
    public void retire(Long id) {
        Battery battery = findBattery(id);
        requireAssociatedPilotManager(battery);
        battery.retire();
        auditService.record(EntityType.BATTERY, id, "BATTERY_RETIRED", "Battery retired");
    }

    @Transactional
    @PreAuthorize("hasAnyRole('PILOT', 'ADMIN')")
    public ChargeResponse charge(Long id, ChargeRequest request) {
        Battery battery = findBattery(id);
        requireAssociatedPilotManager(battery);
        if (!battery.isActive()) {
            throw ApiException.conflict("Retired batteries cannot be charged");
        }
        if (battery.getCycles() != null && battery.getCycles() == Integer.MAX_VALUE) {
            throw ApiException.conflict("Lifetime cycles cannot exceed the maximum integer value");
        }
        if (request.cellVoltages().size() != battery.getCellCount()) {
            throw ApiException.badRequest("A voltage must be supplied for every battery cell");
        }
        validateCellResistances(request, battery.getCellCount());
        Charge charge = chargeRepository.save(new Charge(id, request.chargedAt(), request.capacityCharged(),
                request.cellVoltages(), request.cellResistances()));
        battery.incrementCycles();
        BatteryHealthRecalculator.recalculate(batteryRepository, chargeRepository, id);
        auditService.record(EntityType.BATTERY, id, "BATTERY_CHARGED", "Battery charged; cycle count incremented");
        return ChargeResponse.from(charge);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public PageResponse<ChargeResponse> charges(Long id, int page, int size) {
        findBattery(id);
        Pageable pageable = PageParameters.pageable(page, size);
        return PageResponse.from(chargeRepository.findByBatteryId(id, pageable), ChargeResponse::from);
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public BatteryResponse addPilot(Long batteryId, Long pilotId) {
        Battery battery = findBattery(batteryId);
        Pilot pilot = pilotRepository.findById(pilotId)
                .orElseThrow(() -> ApiException.notFound("Pilot not found"));
        if (battery.addPilot(pilot)) {
            auditService.record(EntityType.BATTERY, batteryId, "BATTERY_PILOT_ADDED",
                    "Pilot " + pilot.getId() + " associated with battery");
        }
        return BatteryResponse.from(battery);
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public void removePilot(Long batteryId, Long pilotId) {
        Battery battery = findBattery(batteryId);
        if (!battery.hasPilot(pilotId)) {
            throw ApiException.notFound("Battery-pilot association not found");
        }
        if (battery.getPilots().size() == 1) {
            throw ApiException.conflict("A battery must remain associated with at least one pilot");
        }
        Pilot pilot = pilotRepository.findById(pilotId)
                .orElseThrow(() -> ApiException.notFound("Battery-pilot association not found"));
        battery.removePilot(pilot);
        auditService.record(EntityType.BATTERY, batteryId, "BATTERY_PILOT_REMOVED",
                "Pilot " + pilot.getId() + " association removed from battery");
    }

    private Battery findBattery(Long id) {
        return batteryRepository.findWithPilotsById(id)
                .orElseThrow(() -> ApiException.notFound("Battery not found"));
    }

    private void requireAssociatedPilotManager(Battery battery) {
        boolean canManage = battery.getPilots().stream()
                .anyMatch(pilot -> accessPolicy.canManagePilot(pilot.getId()));
        if (!canManage) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Management access to an associated pilot is required");
        }
    }

    private void applyCycles(Battery battery, JsonNode cycles) {
        if (cycles == null) {
            return;
        }
        if (cycles.isNull()) {
            battery.setCycles(null);
            return;
        }
        if (cycles.isIntegralNumber() && cycles.canConvertToInt() && cycles.intValue() >= 0) {
            battery.setCycles(cycles.intValue());
            return;
        }
        throw ApiException.badRequest("Lifetime cycles must be a nonnegative integer");
    }

    private String normalizeText(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private void validateCellResistances(ChargeRequest request, int cellCount) {
        var cellResistances = request.cellResistances();
        if (cellResistances == null) {
            return;
        }
        if (cellResistances.isEmpty() || cellResistances.size() != cellCount) {
            throw ApiException.badRequest("A resistance must be supplied for every battery cell");
        }
        if (cellResistances.stream().anyMatch(value -> value == null || value.signum() <= 0)) {
            throw ApiException.badRequest("Each cell resistance must be greater than zero");
        }
    }
}
