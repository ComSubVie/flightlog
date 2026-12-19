package com.flightlog.backend.battery;

import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.user.UserAccount;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class BatteryImportStateHasher {
    private static final int PAGE_SIZE = 100;
    private final BatteryRepository batteryRepository;
    private final ChargeRepository chargeRepository;
    private final PilotRepository pilotRepository;

    public BatteryImportStateHasher(BatteryRepository batteryRepository, ChargeRepository chargeRepository,
            PilotRepository pilotRepository) {
        this.batteryRepository = batteryRepository;
        this.chargeRepository = chargeRepository;
        this.pilotRepository = pilotRepository;
    }

    LoadedState loadState() {
        return new LoadedState(loadBatteries(), loadCharges(), loadPilots());
    }

    String digest() {
        LoadedState loaded = loadState();
        List<String> state = new ArrayList<>();
        appendPilots(state, loaded);
        appendBatteries(state, loaded);
        appendCharges(state, loaded);
        return hash(state);
    }

    private Map<String, Battery> loadBatteries() {
        Map<String, Battery> batteries = new HashMap<>();
        for (Battery battery : batteryRepository.findAllWithPilots()) {
            batteries.put(battery.getTransferKey(), battery);
        }
        return batteries;
    }

    private Map<Long, Pilot> loadPilots() {
        List<Pilot> pilots = pilotRepository.findAll();
        Map<Long, Pilot> result = new HashMap<>();
        List<Long> ids = pilots.stream().map(Pilot::getId).toList();
        if (!ids.isEmpty()) {
            for (Pilot pilot : pilotRepository.findWithManagersByIdIn(ids)) {
                result.put(pilot.getId(), pilot);
            }
        }
        return result;
    }

    private Map<String, ExistingCharge> loadCharges() {
        List<Charge> charges = chargeRepository.findAll();
        List<Long> ids = charges.stream().map(Charge::getId).toList();
        Map<Long, List<BigDecimal>> voltages = loadChargeValues(ids, true);
        Map<Long, List<BigDecimal>> resistances = loadChargeValues(ids, false);
        Map<String, ExistingCharge> result = new HashMap<>();
        for (Charge charge : charges) {
            result.put(charge.getTransferKey(), new ExistingCharge(charge,
                    voltages.getOrDefault(charge.getId(), List.of()), resistances.get(charge.getId())));
        }
        return result;
    }

    private Map<Long, List<BigDecimal>> loadChargeValues(List<Long> ids, boolean voltage) {
        Map<Long, List<BigDecimal>> values = new HashMap<>();
        for (int start = 0; start < ids.size(); start += PAGE_SIZE) {
            List<Long> batch = ids.subList(start, Math.min(start + PAGE_SIZE, ids.size()));
            List<Charge> loaded = voltage
                    ? chargeRepository.findWithVoltagesByIdIn(batch)
                    : chargeRepository.findWithResistancesByIdIn(batch);
            for (Charge charge : loaded) {
                values.put(charge.getId(), voltage ? charge.getCellVoltages() : charge.getCellResistances());
            }
        }
        return values;
    }

    private void appendPilots(List<String> state, LoadedState loaded) {
        List<Pilot> pilots = new ArrayList<>(loaded.pilots().values());
        pilots.sort((left, right) -> left.getTransferKey().compareTo(right.getTransferKey()));
        for (Pilot pilot : pilots) {
            state.add("P:" + pilot.getId() + ":" + pilot.getTransferKey() + ":" + pilot.getVersion()
                    + ":" + pilot.getName() + ":" + pilot.getManagers().stream()
                            .map(UserAccount::getId).sorted().toList());
        }
    }

    private void appendBatteries(List<String> state, LoadedState loaded) {
        List<Battery> batteries = new ArrayList<>(loaded.batteries().values());
        batteries.sort((left, right) -> left.getTransferKey().compareTo(right.getTransferKey()));
        for (Battery battery : batteries) {
            state.add(batteryState(battery));
        }
    }

    private String batteryState(Battery battery) {
        StringBuilder state = new StringBuilder("B:");
        state.append(battery.getId()).append(':').append(battery.getTransferKey()).append(':')
                .append(battery.getVersion()).append(':').append(battery.getName()).append(':')
                .append(battery.getCellCount()).append(':').append(decimal(battery.getCapacity())).append(':')
                .append(decimal(battery.getCRating())).append(':').append(decimal(battery.getChargeCRating()))
                .append(':').append(decimal(battery.getMaxDischargeCRating())).append(':')
                .append(battery.getManufacturer()).append(':').append(battery.getBatteryType()).append(':')
                .append(decimal(battery.getWeightGrams())).append(':').append(battery.getCycles()).append(':')
                .append(battery.getPurchaseDate()).append(':').append(battery.getStatus()).append(':')
                .append(battery.getPilot() == null ? "none" : battery.getPilot().getId()).append(':')
                .append(battery.getPilots().stream().sorted((left, right) ->
                        left.getId().compareTo(right.getId()))
                        .map(pilot -> pilot.getId() + ":" + pilot.getName()).toList());
        return state.toString();
    }

    private void appendCharges(List<String> state, LoadedState loaded) {
        List<ExistingCharge> charges = new ArrayList<>(loaded.charges().values());
        charges.sort((left, right) -> left.charge().getTransferKey()
                .compareTo(right.charge().getTransferKey()));
        for (ExistingCharge charge : charges) {
            state.add(chargeState(charge));
        }
    }

    private String chargeState(ExistingCharge stored) {
        Charge charge = stored.charge();
        return "C:" + charge.getId() + ":" + charge.getTransferKey() + ":" + charge.getVersion() + ":"
                + charge.getBatteryId() + ":" + charge.getChargedAt() + ":"
                + decimal(charge.getCapacityCharged()) + ":"
                + stored.voltages().stream().map(this::decimal).toList() + ":"
                + (stored.resistances() == null ? "none"
                        : stored.resistances().stream().map(this::decimal).toList());
    }

    private String decimal(BigDecimal value) {
        return value == null ? "null" : value.toPlainString();
    }

    private String hash(List<String> values) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String value : values) {
                byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
                digest.update(Integer.toString(bytes.length).getBytes(StandardCharsets.UTF_8));
                digest.update((byte) 0);
                digest.update(bytes);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    record LoadedState(Map<String, Battery> batteries, Map<String, ExistingCharge> charges,
            Map<Long, Pilot> pilots) {
    }

    record ExistingCharge(Charge charge, List<BigDecimal> voltages, List<BigDecimal> resistances) {
    }
}
