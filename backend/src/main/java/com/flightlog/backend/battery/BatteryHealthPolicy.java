package com.flightlog.backend.battery;

import java.math.BigDecimal;

public record BatteryHealthPolicy(
        int version,
        BigDecimal emptyCellVoltage,
        BigDecimal fullCellVoltage,
        BigDecimal minimumExpectedChargePercent,
        BigDecimal voltageSpreadLimit,
        BigDecimal resistanceImbalanceLimit,
        BigDecimal capacityWeight,
        BigDecimal cellVoltageBalanceWeight,
        BigDecimal resistanceImbalanceWeight,
        BigDecimal resistanceGrowthWeight,
        int goodMinimumScore,
        int fairMinimumScore,
        int trendDelta) {
    private static final int CURRENT_VERSION = 1;
    private static final int GOOD_MINIMUM_SCORE = 85;
    private static final int FAIR_MINIMUM_SCORE = 65;
    private static final int TREND_DELTA = 3;
    private static final BigDecimal EMPTY_CELL_VOLTAGE = new BigDecimal("3.50");
    private static final BigDecimal FULL_CELL_VOLTAGE = new BigDecimal("4.20");
    private static final BigDecimal MINIMUM_EXPECTED_CHARGE_PERCENT = new BigDecimal("10");
    private static final BigDecimal VOLTAGE_SPREAD_LIMIT = new BigDecimal("0.05");
    private static final BigDecimal RESISTANCE_IMBALANCE_LIMIT = new BigDecimal("50");
    private static final BigDecimal CAPACITY_WEIGHT = new BigDecimal("0.40");
    private static final BigDecimal CELL_VOLTAGE_BALANCE_WEIGHT = new BigDecimal("0.20");
    private static final BigDecimal RESISTANCE_IMBALANCE_WEIGHT = new BigDecimal("0.20");
    private static final BigDecimal RESISTANCE_GROWTH_WEIGHT = new BigDecimal("0.20");
    public static final BatteryHealthPolicy CURRENT = new BatteryHealthPolicy(
            CURRENT_VERSION,
            EMPTY_CELL_VOLTAGE,
            FULL_CELL_VOLTAGE,
            MINIMUM_EXPECTED_CHARGE_PERCENT,
            VOLTAGE_SPREAD_LIMIT,
            RESISTANCE_IMBALANCE_LIMIT,
            CAPACITY_WEIGHT,
            CELL_VOLTAGE_BALANCE_WEIGHT,
            RESISTANCE_IMBALANCE_WEIGHT,
            RESISTANCE_GROWTH_WEIGHT,
            GOOD_MINIMUM_SCORE,
            FAIR_MINIMUM_SCORE,
            TREND_DELTA);

    public static BatteryHealthPolicy current() {
        return CURRENT;
    }
}
