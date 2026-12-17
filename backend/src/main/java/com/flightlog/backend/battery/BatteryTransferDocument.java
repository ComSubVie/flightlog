package com.flightlog.backend.battery;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Schema(name = "BatteryTransferDocument",
        requiredProperties = {"formatVersion", "batteries", "charges"})
public record BatteryTransferDocument(int formatVersion, List<BatteryRecord> batteries,
        List<ChargeRecord> charges) {
    public static final int FORMAT_VERSION = 1;

    @Schema(name = "BatteryTransferBattery",
            requiredProperties = {"key", "pilotKeys", "name", "cellCount", "capacity", "cRating",
                    "chargeCRating", "maxDischargeCRating", "manufacturer", "batteryType", "weightGrams",
                    "cycles", "purchaseDate", "status"})
    public record BatteryRecord(String key, List<String> pilotKeys, String name, Integer cellCount,
            BigDecimal capacity,
            @Schema(types = {"number", "null"}) BigDecimal cRating,
            @Schema(types = {"number", "null"}) BigDecimal chargeCRating,
            @Schema(types = {"number", "null"}) BigDecimal maxDischargeCRating,
            @Schema(types = {"string", "null"}) String manufacturer,
            @Schema(types = {"string", "null"}) String batteryType,
            @Schema(types = {"number", "null"}) BigDecimal weightGrams,
            @Schema(types = {"integer", "null"}, format = "int32") Integer cycles,
            @Schema(types = {"string", "null"}, format = "date") LocalDate purchaseDate,
            @Schema(allowableValues = {"ACTIVE", "RETIRED"}) String status) {
    }

    @Schema(name = "BatteryTransferCharge",
            requiredProperties = {"key", "batteryKey", "chargedAt", "capacityCharged", "cellVoltages",
                    "cellResistances"})
    public record ChargeRecord(String key, String batteryKey, Instant chargedAt, BigDecimal capacityCharged,
            List<BigDecimal> cellVoltages,
            @Schema(types = {"array", "null"},
                    description = "Ordered per-cell resistances in milliohms; null when not recorded.")
            List<BigDecimal> cellResistances) {
    }
}
