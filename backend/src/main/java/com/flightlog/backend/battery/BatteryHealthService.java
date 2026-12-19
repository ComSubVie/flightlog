package com.flightlog.backend.battery;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BatteryHealthService {
    private static final int PAGE_SIZE = 100;
    private final BatteryRepository batteryRepository;
    private final ChargeRepository chargeRepository;

    public BatteryHealthService(BatteryRepository batteryRepository, ChargeRepository chargeRepository) {
        this.batteryRepository = batteryRepository;
        this.chargeRepository = chargeRepository;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public BatteryHealthResponse health() {
        List<Battery> batteries = loadAllBatteries();
        List<Charge> charges = loadAllCharges();
        Map<Long, List<Charge>> chargesByBattery = new HashMap<>();
        for (Charge charge : charges) {
            chargesByBattery.computeIfAbsent(charge.getBatteryId(), id -> new ArrayList<>()).add(charge);
        }
        List<Long> chargeIds = charges.stream().map(Charge::getId).toList();
        Map<Long, List<BigDecimal>> voltages = loadVoltages(chargeIds);
        Map<Long, List<BigDecimal>> resistances = loadResistances(chargeIds);
        List<BatteryHealthBatteryResponse> healthBatteries = new ArrayList<>();
        for (Battery battery : batteries) {
            List<ChargeResponse> chargeResponses = chargesByBattery
                    .getOrDefault(battery.getId(), List.of()).stream()
                    .sorted(Comparator.comparing(Charge::getChargedAt).thenComparing(Charge::getId))
                    .map(charge -> chargeResponse(charge, voltages, resistances))
                    .toList();
            healthBatteries.add(BatteryHealthBatteryResponse.from(battery, chargeResponses));
        }
        return new BatteryHealthResponse(healthBatteries);
    }

    private ChargeResponse chargeResponse(Charge charge, Map<Long, List<BigDecimal>> voltages,
            Map<Long, List<BigDecimal>> resistances) {
        List<BigDecimal> cellVoltages = voltages.get(charge.getId());
        if (cellVoltages == null) {
            cellVoltages = charge.getCellVoltages();
        }
        List<BigDecimal> cellResistances = resistances.containsKey(charge.getId())
                ? resistances.get(charge.getId())
                : charge.getCellResistances();
        return new ChargeResponse(charge.getId(), charge.getBatteryId(), charge.getChargedAt(),
                charge.getCapacityCharged(), cellVoltages, cellResistances);
    }

    private List<Battery> loadAllBatteries() {
        List<Battery> batteries = new ArrayList<>();
        int pageNumber = 0;
        Page<Battery> page;
        do {
            page = batteryRepository.findAll(PageRequest.of(pageNumber++, PAGE_SIZE,
                    Sort.by(Sort.Direction.ASC, "id")));
            batteries.addAll(page.getContent());
        } while (page.hasNext());
        batteries.sort(Comparator.comparing(Battery::getId));
        return batteries;
    }

    private List<Charge> loadAllCharges() {
        List<Charge> charges = new ArrayList<>();
        int pageNumber = 0;
        Page<Charge> page;
        do {
            page = chargeRepository.findAll(PageRequest.of(pageNumber++, PAGE_SIZE,
                    Sort.by(Sort.Direction.ASC, "id")));
            charges.addAll(page.getContent());
        } while (page.hasNext());
        return charges;
    }

    private Map<Long, List<BigDecimal>> loadVoltages(List<Long> chargeIds) {
        Map<Long, List<BigDecimal>> voltages = new HashMap<>();
        for (int start = 0; start < chargeIds.size(); start += PAGE_SIZE) {
            List<Long> batch = chargeIds.subList(start, Math.min(start + PAGE_SIZE, chargeIds.size()));
            for (Charge charge : chargeRepository.findWithVoltagesByIdIn(batch)) {
                voltages.put(charge.getId(), charge.getCellVoltages());
            }
        }
        return voltages;
    }

    private Map<Long, List<BigDecimal>> loadResistances(List<Long> chargeIds) {
        Map<Long, List<BigDecimal>> resistances = new HashMap<>();
        for (int start = 0; start < chargeIds.size(); start += PAGE_SIZE) {
            List<Long> batch = chargeIds.subList(start, Math.min(start + PAGE_SIZE, chargeIds.size()));
            for (Charge charge : chargeRepository.findWithResistancesByIdIn(batch)) {
                resistances.put(charge.getId(), charge.getCellResistances());
            }
        }
        return resistances;
    }
}
