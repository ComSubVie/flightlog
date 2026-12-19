package com.flightlog.backend.battery;

import com.flightlog.backend.pilot.Pilot;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public record BatteryImportPlan(List<PlannedBattery> batteries, List<PlannedCharge> charges) {
    static BatteryImportPlan build(BatteryTransferDocument document, BatteryImportRequest request,
            BatteryImportStateHasher.LoadedState state) {
        return new BatteryImportPlan(planBatteries(document.batteries(), request, state),
                planCharges(document.charges(), state));
    }

    public BatteryImportCounts counts() {
        return new BatteryImportCounts(countBatteries(), countCharges());
    }

    private BatteryImportCounts.ActionCounts countBatteries() {
        int[] totals = new int[3];
        for (PlannedBattery item : batteries) {
            add(totals, item.existing() == null, item.noOp());
        }
        return new BatteryImportCounts.ActionCounts(totals[0], totals[1], totals[2]);
    }

    private BatteryImportCounts.ActionCounts countCharges() {
        int[] totals = new int[3];
        for (PlannedCharge item : charges) {
            add(totals, item.existing() == null, item.noOp());
        }
        return new BatteryImportCounts.ActionCounts(totals[0], totals[1], totals[2]);
    }

    private void add(int[] totals, boolean created, boolean noOp) {
        if (created) {
            totals[0]++;
        } else if (noOp) {
            totals[2]++;
        } else {
            totals[1]++;
        }
    }

    private static List<PlannedBattery> planBatteries(List<BatteryTransferDocument.BatteryRecord> records,
            BatteryImportRequest request, BatteryImportStateHasher.LoadedState state) {
        List<PlannedBattery> planned = new ArrayList<>();
        for (BatteryTransferDocument.BatteryRecord record : records) {
            planned.add(planBattery(record, request, state));
        }
        return planned;
    }

    private static PlannedBattery planBattery(BatteryTransferDocument.BatteryRecord record,
            BatteryImportRequest request, BatteryImportStateHasher.LoadedState state) {
        List<Long> selectedIds = request.assignments().getOrDefault(record.key(), request.defaultPilotIds());
        List<Pilot> selectedPilots = sortedPilots(new ArrayList<>(
                selectedIds.stream().map(state.pilots()::get).toList()));
        Battery existing = state.batteries().get(record.key());
        List<Pilot> existingPilots = existing == null ? List.of()
                : sortedPilots(new ArrayList<>(existing.getPilots()));
        boolean noOp = existing != null && batteryNoOp(existing, record, selectedPilots);
        return new PlannedBattery(record, existing, existingPilots, selectedPilots, noOp);
    }

    private static List<PlannedCharge> planCharges(List<BatteryTransferDocument.ChargeRecord> records,
            BatteryImportStateHasher.LoadedState state) {
        List<PlannedCharge> planned = new ArrayList<>();
        for (BatteryTransferDocument.ChargeRecord record : records) {
            var existing = state.charges().get(record.key());
            boolean noOp = existing != null
                    && chargeNoOp(existing.charge(), existing, record, state.batteries());
            planned.add(new PlannedCharge(record, existing == null ? null : existing.charge(), noOp));
        }
        return planned;
    }

    private static boolean batteryNoOp(Battery existing, BatteryTransferDocument.BatteryRecord incoming,
            List<Pilot> selectedPilots) {
        return identityMatches(existing, incoming) && metadataMatches(existing, incoming)
                && addsNoPilot(existing, selectedPilots);
    }

    private static boolean chargeNoOp(Charge existing, BatteryImportStateHasher.ExistingCharge stateCharge,
            BatteryTransferDocument.ChargeRecord incoming, Map<String, Battery> batteries) {
        if (!chargeTargetMatches(existing, incoming.batteryKey(), batteries)) {
            return false;
        }
        if (!sameText(existing.getChargedAt(), incoming.chargedAt())) {
            return false;
        }
        if (!sameDecimal(existing.getCapacityCharged(), incoming.capacityCharged())) {
            return false;
        }
        if (!sameDecimals(stateCharge.voltages(), incoming.cellVoltages())) {
            return false;
        }
        return sameDecimals(stateCharge.resistances(), incoming.cellResistances());
    }

    private static List<Pilot> sortedPilots(List<Pilot> pilots) {
        pilots.sort((left, right) -> left.getId().compareTo(right.getId()));
        return pilots;
    }

    private static boolean addsNoPilot(Battery existing, List<Pilot> selectedPilots) {
        return selectedPilots.stream().allMatch(pilot -> existing.hasPilot(pilot.getId()));
    }

    private static boolean identityMatches(Battery existing, BatteryTransferDocument.BatteryRecord incoming) {
        if (!sameText(existing.getName(), incoming.name())) {
            return false;
        }
        if (!sameText(existing.getCellCount(), incoming.cellCount())) {
            return false;
        }
        if (!sameDecimal(existing.getCapacity(), incoming.capacity())) {
            return false;
        }
        if (!sameDecimal(existing.getCRating(), incoming.cRating())) {
            return false;
        }
        if (!sameDecimal(existing.getChargeCRating(), incoming.chargeCRating())) {
            return false;
        }
        return sameDecimal(existing.getMaxDischargeCRating(), incoming.maxDischargeCRating());
    }

    private static boolean metadataMatches(Battery existing, BatteryTransferDocument.BatteryRecord incoming) {
        if (!sameText(existing.getManufacturer(),
                BatteryImportPreviewQuery.normalizeText(incoming.manufacturer()))) {
            return false;
        }
        if (!sameText(existing.getBatteryType(),
                BatteryImportPreviewQuery.normalizeText(incoming.batteryType()))) {
            return false;
        }
        if (!sameDecimal(existing.getWeightGrams(), incoming.weightGrams())) {
            return false;
        }
        if (!sameText(existing.getCycles(), incoming.cycles())) {
            return false;
        }
        if (!sameText(existing.getPurchaseDate(), incoming.purchaseDate())) {
            return false;
        }
        return existing.getStatus() != null && existing.getStatus().name().equals(incoming.status());
    }

    private static boolean chargeTargetMatches(Charge existing, String batteryKey, Map<String, Battery> batteries) {
        Battery target = batteries.get(batteryKey);
        return target != null && target.getId() != null && target.getId().equals(existing.getBatteryId());
    }

    private static boolean sameDecimals(List<BigDecimal> left, List<BigDecimal> right) {
        if (left == null || right == null) {
            return left == null && right == null;
        }
        if (left.size() != right.size()) {
            return false;
        }
        for (int index = 0; index < left.size(); index++) {
            if (!sameDecimal(left.get(index), right.get(index))) {
                return false;
            }
        }
        return true;
    }

    private static boolean sameDecimal(BigDecimal left, BigDecimal right) {
        if (left == null || right == null) {
            return left == null && right == null;
        }
        return left.compareTo(right) == 0;
    }

    private static boolean sameText(Object left, Object right) {
        if (left == null || right == null) {
            return left == null && right == null;
        }
        return left.equals(right);
    }

    public record PlannedBattery(BatteryTransferDocument.BatteryRecord incoming, Battery existing,
            List<Pilot> existingPilots, List<Pilot> selectedPilots, boolean noOp) {
    }

    public record PlannedCharge(BatteryTransferDocument.ChargeRecord incoming, Charge existing, boolean noOp) {
    }
}
