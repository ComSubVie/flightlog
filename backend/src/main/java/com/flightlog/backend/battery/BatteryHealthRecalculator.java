package com.flightlog.backend.battery;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class BatteryHealthRecalculator {
    private static final int PAGE_SIZE = 100;
    private final BatteryRepository batteryRepository;
    private final ChargeRepository chargeRepository;

    public BatteryHealthRecalculator(BatteryRepository batteryRepository, ChargeRepository chargeRepository) {
        this.batteryRepository = batteryRepository;
        this.chargeRepository = chargeRepository;
    }

    @Transactional
    public void recalculate(Long batteryId) {
        recalculate(batteryRepository, chargeRepository, batteryId);
    }

    public static void recalculate(BatteryRepository batteryRepository, ChargeRepository chargeRepository,
            Long batteryId) {
        Battery battery = batteryRepository.findById(batteryId)
                .orElseThrow(() -> new IllegalArgumentException("Battery not found: " + batteryId));
        History history = loadHistory(battery, chargeRepository);
        apply(history.battery(), history.charges(), inputs(history), BatteryHealthPolicy.current());
    }

    @Transactional
    public void recalculateChangedImports(BatteryImportPlan plan) {
        List<String> keys = new ArrayList<>();
        for (BatteryImportPlan.PlannedBattery item : plan.batteries()) {
            if (!item.noOp()) {
                keys.add(item.incoming().key());
            }
        }
        for (BatteryImportPlan.PlannedCharge item : plan.charges()) {
            if (!item.noOp()) {
                keys.add(item.incoming().batteryKey());
            }
        }
        recalculateTransferKeys(keys);
    }

    private void recalculateTransferKeys(Collection<String> transferKeys) {
        if (transferKeys.isEmpty()) {
            return;
        }
        BatteryHealthPolicy policy = BatteryHealthPolicy.current();
        for (Battery battery : batteryRepository.findAllWithPilots()) {
            if (transferKeys.contains(battery.getTransferKey())) {
                History history = loadHistory(battery, chargeRepository);
                apply(battery, history.charges(), inputs(history), policy);
            }
        }
    }

    @Transactional
    public int recalculateOutdated() {
        return recalculateOutdated(false);
    }

    private int recalculateOutdated(boolean skipUntouchedRows) {
        BatteryHealthPolicy policy = BatteryHealthPolicy.current();
        int recalculated = 0;
        for (Battery battery : batteryRepository.findAll()) {
            History history = loadHistory(battery, chargeRepository);
            if (isOutdated(battery, history.charges(), policy.version())
                    && (!skipUntouchedRows || hasStoredHealth(battery, history.charges()))) {
                apply(battery, history.charges(), inputs(history), policy);
                recalculated++;
            }
        }
        return recalculated;
    }

    @Transactional
    public int recalculateStartupOutdated() {
        return recalculateOutdated(true);
    }

    public static void recalculateLoaded(Battery battery, Collection<Charge> charges) {
        List<Charge> history = new ArrayList<>(charges);
        List<BatteryHealthCalculator.ChargeInput> inputs = new ArrayList<>();
        for (Charge charge : history) {
            inputs.add(new BatteryHealthCalculator.ChargeInput(charge.getId(), charge.getChargedAt(),
                    charge.getCapacityCharged(), charge.getCellVoltages(), charge.getCellResistances()));
        }
        apply(battery, history, inputs, BatteryHealthPolicy.current());
    }

    private static History loadHistory(Battery battery, ChargeRepository chargeRepository) {
        List<Charge> charges = loadCharges(battery.getId(), chargeRepository);
        List<Long> ids = charges.stream().map(Charge::getId).toList();
        Map<Long, List<BigDecimal>> voltages = loadValues(ids, chargeRepository, true);
        Map<Long, List<BigDecimal>> resistances = loadValues(ids, chargeRepository, false);
        return new History(battery, charges, voltages, resistances);
    }

    private static List<Charge> loadCharges(Long batteryId, ChargeRepository chargeRepository) {
        List<Charge> charges = new ArrayList<>();
        int pageNumber = 0;
        Page<Charge> page;
        Sort sort = Sort.by(Sort.Order.asc("chargedAt"), Sort.Order.asc("id"));
        do {
            page = chargeRepository.findByBatteryId(batteryId, PageRequest.of(pageNumber++, PAGE_SIZE, sort));
            charges.addAll(page.getContent());
        } while (page.hasNext());
        return charges;
    }

    private static Map<Long, List<BigDecimal>> loadValues(List<Long> ids, ChargeRepository chargeRepository,
            boolean voltages) {
        Map<Long, List<BigDecimal>> values = new HashMap<>();
        for (int start = 0; start < ids.size(); start += PAGE_SIZE) {
            int end = Math.min(start + PAGE_SIZE, ids.size());
            List<Long> batch = ids.subList(start, end);
            List<Charge> loaded = voltages
                    ? chargeRepository.findWithVoltagesByIdIn(batch)
                    : chargeRepository.findWithResistancesByIdIn(batch);
            for (Charge charge : loaded) {
                values.put(charge.getId(), voltages ? charge.getCellVoltages() : charge.getCellResistances());
            }
        }
        return values;
    }

    private static List<BatteryHealthCalculator.ChargeInput> inputs(History history) {
        List<BatteryHealthCalculator.ChargeInput> inputs = new ArrayList<>();
        for (Charge charge : history.charges()) {
            List<BigDecimal> voltages = history.voltages().containsKey(charge.getId())
                    ? history.voltages().get(charge.getId()) : charge.getCellVoltages();
            List<BigDecimal> resistances = history.resistances().containsKey(charge.getId())
                    ? history.resistances().get(charge.getId()) : charge.getCellResistances();
            inputs.add(new BatteryHealthCalculator.ChargeInput(charge.getId(), charge.getChargedAt(),
                    charge.getCapacityCharged(), voltages, resistances));
        }
        return inputs;
    }

    private static boolean hasStoredHealth(Battery battery, List<Charge> charges) {
        if (battery.getHealthScore() != null || battery.getHealthStatus() != null
                || battery.getHealthTrend() != null || battery.getHealthAlgorithmVersion() != null) {
            return true;
        }
        return charges.stream().anyMatch(charge -> charge.getHealthScore() != null
                || charge.getHealthAlgorithmVersion() != null);
    }

    private static boolean isOutdated(Battery battery, List<Charge> charges, int version) {
        if (!Objects.equals(battery.getHealthAlgorithmVersion(), version)) {
            return true;
        }
        if (battery.getHealthStatus() == null || battery.getHealthTrend() == null) {
            return true;
        }
        if ((battery.getHealthScore() == null) != charges.isEmpty()) {
            return true;
        }
        return charges.stream().anyMatch(charge -> chargeOutdated(charge, version));
    }

    private static boolean chargeOutdated(Charge charge, int version) {
        return charge.getHealthScore() == null
                || !Objects.equals(charge.getHealthAlgorithmVersion(), version);
    }

    private static void apply(Battery battery, List<Charge> charges,
            List<BatteryHealthCalculator.ChargeInput> inputs, BatteryHealthPolicy policy) {
        BatteryHealthCalculator calculator = new BatteryHealthCalculator(policy);
        BatteryHealthCalculator.BatteryHealthResult result = calculator.calculate(
                new BatteryHealthCalculator.BatteryInput(battery.getCapacity(), inputs));
        Map<Long, Integer> scores = result.chargeScores();
        for (Charge charge : charges) {
            charge.updateHealth(scores.get(charge.getId()), policy.version());
        }
        battery.updateHealth(result.score(), result.status(), result.trend(), policy.version());
    }

    private record History(Battery battery, List<Charge> charges, Map<Long, List<BigDecimal>> voltages,
            Map<Long, List<BigDecimal>> resistances) {
    }
}
