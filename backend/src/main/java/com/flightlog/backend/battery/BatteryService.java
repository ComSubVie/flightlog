package com.flightlog.backend.battery;

import com.flightlog.backend.audit.AuditService;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.common.web.PageParameters;
import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.security.AccessPolicy;
import tools.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
        updateOptionalFields(battery, request);
        battery = batteryRepository.save(battery);
        auditService.record(EntityType.BATTERY, battery.getId(), "BATTERY_CREATED", "Battery created");
        return BatteryResponse.from(battery);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public PageResponse<BatteryResponse> list(int page, int size) {
        Pageable pageable = PageParameters.pageable(page, size);
        return PageResponse.from(batteryRepository.findAll(pageable), BatteryResponse::from);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public BatteryResponse get(Long id) {
        return BatteryResponse.from(findBattery(id));
    }

    @Transactional
    @PreAuthorize("hasAnyRole('PILOT', 'ADMIN')")
    public BatteryResponse update(Long id, BatteryRequest request) {
        Battery battery = findBattery(id);
        accessPolicy.requirePilotManager(battery.getPilot().getId());
        if (!battery.getPilot().getId().equals(request.pilotId())) {
            throw ApiException.badRequest("A battery cannot be reassigned to another pilot");
        }
        battery.update(request.name(), request.cellCount(), request.capacity(), request.cRating());
        updateOptionalFields(battery, request);
        auditService.record(EntityType.BATTERY, id, "BATTERY_UPDATED", "Battery updated");
        return BatteryResponse.from(battery);
    }

    @Transactional
    @PreAuthorize("hasAnyRole('PILOT', 'ADMIN')")
    public void retire(Long id) {
        Battery battery = findBattery(id);
        accessPolicy.requirePilotManager(battery.getPilot().getId());
        battery.retire();
        auditService.record(EntityType.BATTERY, id, "BATTERY_RETIRED", "Battery retired");
    }

    @Transactional
    @PreAuthorize("hasAnyRole('PILOT', 'ADMIN')")
    public ChargeResponse charge(Long id, ChargeRequest request) {
        Battery battery = findBattery(id);
        accessPolicy.requirePilotManager(battery.getPilot().getId());
        if (battery.getStatus() != BatteryStatus.ACTIVE) {
            throw ApiException.conflict("Retired batteries cannot be charged");
        }
        if (battery.getCycles() != null && battery.getCycles() == Integer.MAX_VALUE) {
            throw ApiException.conflict("Lifetime cycles cannot exceed the maximum integer value");
        }
        if (request.cellVoltages().size() != battery.getCellCount()) {
            throw ApiException.badRequest("A voltage must be supplied for every battery cell");
        }
        validateCellResistances(request.cellResistances(), battery.getCellCount());
        Charge charge = chargeRepository.save(new Charge(id, request.chargedAt(), request.capacityCharged(),
                request.cellVoltages(), request.cellResistances()));
        battery.incrementCycles();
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

    private Battery findBattery(Long id) {
        return batteryRepository.findWithPilotById(id).orElseThrow(() -> ApiException.notFound("Battery not found"));
    }

    private void updateOptionalFields(Battery battery, BatteryRequest request) {
        battery.setPurchaseDate(request.purchaseDate());
        battery.setWeightGrams(request.weightGrams());
        battery.setMetadata(normalizeText(request.manufacturer()), normalizeText(request.batteryType()),
                request.chargeCRating(), request.maxDischargeCRating());
        JsonNode cycles = request.cycles();
        if (cycles != null) {
            if (cycles.isNull()) {
                battery.setCycles(null);
            } else if (cycles.isIntegralNumber() && cycles.canConvertToInt() && cycles.intValue() >= 0) {
                battery.setCycles(cycles.intValue());
            } else {
                throw ApiException.badRequest("Lifetime cycles must be a nonnegative integer");
            }
        }
    }

    private String normalizeText(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private void validateCellResistances(List<BigDecimal> cellResistances, int cellCount) {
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