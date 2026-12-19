package com.flightlog.backend.battery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BatteryHealthCalculatorTest {
    private static final Instant T1 = Instant.parse("2026-01-01T10:00:00Z");
    private static final Instant T2 = Instant.parse("2026-01-02T10:00:00Z");
    private static final Instant T3 = Instant.parse("2026-01-03T10:00:00Z");
    private static final Instant T4 = Instant.parse("2026-01-04T10:00:00Z");
    private static final Instant T5 = Instant.parse("2026-01-05T10:00:00Z");

    @Test
    void currentPolicyContainsVersionAndDocumentedTunableValues() {
        BatteryHealthPolicy policy = BatteryHealthPolicy.current();
        assertEquals(1, policy.version());
        assertDecimal("3.50", policy.emptyCellVoltage());
        assertDecimal("4.20", policy.fullCellVoltage());
        assertDecimal("10", policy.minimumExpectedChargePercent());
        assertDecimal("0.05", policy.voltageSpreadLimit());
        assertDecimal("50", policy.resistanceImbalanceLimit());
        assertDecimal("0.40", policy.capacityWeight());
        assertDecimal("0.20", policy.cellVoltageBalanceWeight());
        assertDecimal("0.20", policy.resistanceImbalanceWeight());
        assertDecimal("0.20", policy.resistanceGrowthWeight());
        assertEquals(85, policy.goodMinimumScore());
        assertEquals(65, policy.fairMinimumScore());
        assertEquals(3, policy.trendDelta());
        assertEquals(policy, BatteryHealthPolicy.CURRENT);
    }

    @Test
    void calculatesCapacityScoreAndWeightedTotal() {
        BatteryHealthCalculator calculator = new BatteryHealthCalculator(BatteryHealthPolicy.current());
        BatteryHealthCalculator.BatteryHealthResult result = calculator.calculate(
                new BatteryHealthCalculator.BatteryInput(
                        decimal("1000"), List.of(charge(1, T1, "500", List.of("3.50"), null))));
        assertEquals(67, result.score());
        assertEquals(BatteryHealthStatus.FAIR, result.status());
        assertEquals(BatteryHealthTrend.UNKNOWN, result.trend());
        assertEquals(Map.of(1L, 67), result.chargeScores());
        BatteryHealthCalculator.ChargeHealthResult charge = result.chargeResults().get(0);
        assertDecimal("50", charge.capacityHealthScore());
        assertDecimal("100", charge.cellVoltageBalanceScore());
        assertNull(charge.resistanceImbalanceScore());
        assertNull(charge.resistanceGrowthScore());
        assertEquals(BatteryHealthPolicy.current().version(), result.algorithmVersion());
    }

    @Test
    void handlesExpectedChargeBoundaryAndCarriesForwardCapacityScore() {
        BatteryHealthCalculator calculator = new BatteryHealthCalculator(BatteryHealthPolicy.current());
        BatteryHealthCalculator.BatteryHealthResult result = calculator.calculate(
                new BatteryHealthCalculator.BatteryInput(decimal("1000"), List.of(
                        charge(1, T1, "50", List.of("4.130"), null),
                        charge(2, T2, "500", List.of("4.160"), null))));
        BatteryHealthCalculator.ChargeHealthResult boundary = chargeResult(result, 1);
        BatteryHealthCalculator.ChargeHealthResult carried = chargeResult(result, 2);
        assertDecimal("50", boundary.capacityHealthScore());
        assertDecimal("50", carried.capacityHealthScore());
        assertDecimal("100", carried.cellVoltageBalanceScore());

        BatteryHealthCalculator.BatteryHealthResult omitted = calculator.calculate(
                new BatteryHealthCalculator.BatteryInput(decimal("1000"),
                        List.of(charge(3, T1, "200", List.of("4.160"), null))));
        assertNull(chargeResult(omitted, 3).capacityHealthScore());
        assertDecimal("100", chargeResult(omitted, 3).cellVoltageBalanceScore());
        assertEquals(100, omitted.score());
    }

    @Test
    void usesEarliestResistanceBaselineAndCarriesResistanceScoresForward() {
        BatteryHealthCalculator calculator = new BatteryHealthCalculator(BatteryHealthPolicy.current());
        BatteryHealthCalculator.BatteryHealthResult result = calculator.calculate(
                new BatteryHealthCalculator.BatteryInput(decimal("1000"), List.of(
                        charge(1, T1, "500", List.of("3.50"), null),
                        charge(2, T2, "500", List.of("3.50"), List.of("10", "10")),
                        charge(3, T3, "500", List.of("3.50"), List.of("12", "12")),
                        charge(4, T4, "500", List.of("3.50"), null),
                        charge(5, T5, "500", List.of("3.50"), List.of("20", "20")))));
        BatteryHealthCalculator.ChargeHealthResult first = chargeResult(result, 1);
        assertNull(first.resistanceImbalanceScore());
        assertNull(first.resistanceGrowthScore());
        BatteryHealthCalculator.ChargeHealthResult baseline = chargeResult(result, 2);
        assertDecimal("100", baseline.resistanceImbalanceScore());
        assertDecimal("100", baseline.resistanceGrowthScore());
        BatteryHealthCalculator.ChargeHealthResult second = chargeResult(result, 3);
        assertDecimal("100", second.resistanceImbalanceScore());
        assertDecimal("83.33333333333333333333333333333333", second.resistanceGrowthScore());
        BatteryHealthCalculator.ChargeHealthResult carried = chargeResult(result, 4);
        assertDecimal("100", carried.resistanceImbalanceScore());
        assertDecimal("83.33333333333333333333333333333333", carried.resistanceGrowthScore());
        BatteryHealthCalculator.ChargeHealthResult later = chargeResult(result, 5);
        assertDecimal("100", later.resistanceImbalanceScore());
        assertDecimal("50", later.resistanceGrowthScore());
    }

    @Test
    void renormalizesWeightsWhenResistanceComponentsAreMissing() {
        BatteryHealthPolicy policy = policy(1, "3.50", "4.20", "10", "0.05", "50",
                "0.60", "0.20", "0.10", "0.10", 85, 65, 3);
        BatteryHealthCalculator calculator = new BatteryHealthCalculator(policy);
        BatteryHealthCalculator.BatteryHealthResult result = calculator.calculate(
                new BatteryHealthCalculator.BatteryInput(decimal("1000"),
                        List.of(charge(1, T1, "500", List.of("3.50", "3.50"), null))));
        assertEquals(63, result.score());
    }

    @Test
    void roundsHalfUpAndClampsComponents() {
        BatteryHealthCalculator calculator = new BatteryHealthCalculator(BatteryHealthPolicy.current());
        BatteryHealthCalculator.BatteryHealthResult halfUp = calculator.calculate(
                new BatteryHealthCalculator.BatteryInput(decimal("1000"),
                        List.of(charge(1, T1, "767.50", List.of("3.50"), null))));
        assertDecimal("76.75", chargeResult(halfUp, 1).capacityHealthScore());
        assertEquals(85, halfUp.score());
        assertEquals(BatteryHealthStatus.GOOD, halfUp.status());

        BatteryHealthCalculator.BatteryHealthResult clamped = calculator.calculate(
                new BatteryHealthCalculator.BatteryInput(decimal("1000"),
                        List.of(charge(1, T1, "500", List.of("4.130"), null),
                                charge(2, T2, "500", List.of("3.50", "3.80"),
                                        List.of("1", "4")))));
        assertDecimal("100", chargeResult(clamped, 1).capacityHealthScore());
        BatteryHealthCalculator.ChargeHealthResult spread = chargeResult(clamped, 2);
        assertDecimal("0", spread.cellVoltageBalanceScore());
        assertDecimal("0", spread.resistanceImbalanceScore());
        assertDecimal("100", spread.resistanceGrowthScore());
        assertEquals(45, clamped.chargeScores().get(2L));
        BatteryHealthCalculator.BatteryHealthResult growthClamp = calculator.calculate(
                new BatteryHealthCalculator.BatteryInput(decimal("1000"), List.of(
                        charge(4, T1, "500", List.of("3.50"), List.of("30", "30")),
                        charge(5, T2, "500", List.of("3.50"), List.of("10", "10")))));
        assertDecimal("100", chargeResult(growthClamp, 5).resistanceGrowthScore());
        assertEquals(80, growthClamp.score());
    }

    @Test
    void appliesStatusBoundariesAtSixtyFiveAndEightyFive() {
        BatteryHealthCalculator calculator = new BatteryHealthCalculator(BatteryHealthPolicy.current());
        assertEquals(BatteryHealthStatus.POOR, scoreStatus(calculator, "460"));
        assertEquals(BatteryHealthStatus.FAIR, scoreStatus(calculator, "475"));
        assertEquals(BatteryHealthStatus.FAIR, scoreStatus(calculator, "760"));
        assertEquals(BatteryHealthStatus.GOOD, scoreStatus(calculator, "775"));
    }

    @Test
    void appliesTrendBoundariesAndOrdersChargesByTimeThenId() {
        BatteryHealthCalculator calculator = new BatteryHealthCalculator(BatteryHealthPolicy.current());
        BatteryHealthCalculator.BatteryHealthResult improving = calculator.calculate(
                new BatteryHealthCalculator.BatteryInput(decimal("1000"), List.of(
                        charge(2, T2, "510", List.of("3.50"), null),
                        charge(1, T1, "465", List.of("3.50"), null))));
        assertEquals(67, improving.score());
        assertEquals(BatteryHealthTrend.IMPROVING, improving.trend());

        BatteryHealthCalculator.BatteryHealthResult declining = calculator.calculate(
                new BatteryHealthCalculator.BatteryInput(decimal("1000"), List.of(
                        charge(1, T1, "510", List.of("3.50"), null),
                        charge(2, T2, "465", List.of("3.50"), null))));
        assertEquals(64, declining.score());
        assertEquals(BatteryHealthTrend.DECLINING, declining.trend());

        BatteryHealthCalculator.BatteryHealthResult stable = calculator.calculate(
                new BatteryHealthCalculator.BatteryInput(decimal("1000"), List.of(
                        charge(1, T1, "465", List.of("3.50"), null),
                        charge(2, T2, "495", List.of("3.50"), null))));
        assertEquals(66, stable.score());
        assertEquals(BatteryHealthTrend.STABLE, stable.trend());

        BatteryHealthCalculator.BatteryHealthResult tied = calculator.calculate(
                new BatteryHealthCalculator.BatteryInput(decimal("1000"), List.of(
                        charge(5, T1, "510", List.of("3.50"), null),
                        charge(4, T1, "465", List.of("3.50"), null))));
        assertEquals(67, tied.score());
        assertEquals(BatteryHealthTrend.IMPROVING, tied.trend(), "tie order uses the higher id last");

        BatteryHealthCalculator.BatteryHealthResult single = calculator.calculate(
                new BatteryHealthCalculator.BatteryInput(decimal("1000"),
                        List.of(charge(1, T1, "510", List.of("3.50"), null))));
        assertEquals(BatteryHealthTrend.UNKNOWN, single.trend());

        BatteryHealthCalculator.BatteryHealthResult empty = calculator.calculate(
                new BatteryHealthCalculator.BatteryInput(decimal("1000"), List.of()));
        assertNull(empty.score());
        assertEquals(BatteryHealthStatus.UNKNOWN, empty.status());
        assertEquals(BatteryHealthTrend.UNKNOWN, empty.trend());
        assertTrue(empty.chargeScores().isEmpty());
    }

    @Test
    void customPolicyChangesWeightsVoltagesThresholdsAndBands() {
        BatteryHealthPolicy custom = policy(9, "3.00", "4.00", "20", "0.10", "25",
                "0.50", "0.25", "0.15", "0.10", 90, 70, 5);
        BatteryHealthCalculator calculator = new BatteryHealthCalculator(custom);
        BatteryHealthCalculator.BatteryHealthResult result = calculator.calculate(
                new BatteryHealthCalculator.BatteryInput(decimal("1000"), List.of(
                        charge(1, T1, "500", List.of("3.50"), List.of("10", "10")),
                        charge(2, T2, "500", List.of("3.50"), List.of("10", "10")))));
        assertEquals(9, result.algorithmVersion());
        BatteryHealthCalculator.ChargeHealthResult detail = chargeResult(result, 1);
        assertDecimal("100", detail.capacityHealthScore());
        assertDecimal("100", detail.cellVoltageBalanceScore());
        assertDecimal("100", detail.resistanceImbalanceScore());
        assertDecimal("100", detail.resistanceGrowthScore());
        assertEquals(100, result.score());
        assertEquals(BatteryHealthStatus.GOOD, result.status());
        assertEquals(BatteryHealthTrend.STABLE, result.trend(), "equal scores remain stable with trend delta 5");
        BatteryHealthCalculator.BatteryHealthResult improving = calculator.calculate(
                new BatteryHealthCalculator.BatteryInput(decimal("1000"), List.of(
                        charge(1, T1, "400", List.of("3.50"), List.of("10", "10")),
                        charge(2, T2, "450", List.of("3.50"), List.of("10", "10")))));
        assertEquals(90, improving.chargeScores().get(1L));
        assertEquals(95, improving.chargeScores().get(2L));
        assertEquals(BatteryHealthTrend.IMPROVING, improving.trend(), "a change of five meets trend delta 5");

        BatteryHealthPolicy bands = policy(2, "3.50", "4.20", "10", "0.05", "50",
                "0.40", "0.20", "0.20", "0.20", 60, 40, 3);
        BatteryHealthCalculator customBands = new BatteryHealthCalculator(bands);
        BatteryHealthCalculator.BatteryHealthResult changedBand = customBands.calculate(
                new BatteryHealthCalculator.BatteryInput(decimal("1000"),
                        List.of(charge(1, T1, "500", List.of("3.50"), null))));
        assertEquals(67, changedBand.score());
        assertEquals(BatteryHealthStatus.GOOD, changedBand.status());

        BatteryHealthPolicy widerTrend = policy(3, "3.50", "4.20", "10", "0.05", "50",
                "0.40", "0.20", "0.20", "0.20", 85, 65, 5);
        BatteryHealthCalculator widerTrendCalculator = new BatteryHealthCalculator(widerTrend);
        BatteryHealthCalculator.BatteryHealthResult widerTrendResult = widerTrendCalculator.calculate(
                new BatteryHealthCalculator.BatteryInput(decimal("1000"), List.of(
                        charge(1, T1, "465", List.of("3.50"), null),
                        charge(2, T2, "525", List.of("3.50"), null))));
        assertEquals(64, widerTrendResult.chargeScores().get(1L));
        assertEquals(68, widerTrendResult.chargeScores().get(2L));
        assertEquals(BatteryHealthTrend.STABLE, widerTrendResult.trend(), "a change of four stays stable at delta 5");
        BatteryHealthCalculator.BatteryHealthResult defaultTrend = new BatteryHealthCalculator(
                BatteryHealthPolicy.current()).calculate(new BatteryHealthCalculator.BatteryInput(decimal("1000"),
                        List.of(charge(1, T1, "465", List.of("3.50"), null),
                                charge(2, T2, "525", List.of("3.50"), null))));
        assertEquals(BatteryHealthTrend.IMPROVING, defaultTrend.trend());
    }

    private BatteryHealthStatus scoreStatus(BatteryHealthCalculator calculator, String capacityCharged) {
        return calculator.calculate(new BatteryHealthCalculator.BatteryInput(decimal("1000"),
                List.of(charge(1, T1, capacityCharged, List.of("3.50"), null)))).status();
    }

    private BatteryHealthCalculator.ChargeHealthResult chargeResult(
            BatteryHealthCalculator.BatteryHealthResult result, long id) {
        return result.chargeResults().stream().filter(item -> item.id() == id).findFirst().orElseThrow();
    }

    private BatteryHealthPolicy policy(int version, String emptyVoltage, String fullVoltage,
            String minimumExpected, String spreadLimit, String imbalanceLimit, String capacityWeight,
            String voltageWeight, String imbalanceWeight, String growthWeight, int goodMinimum,
            int fairMinimum, int trendDelta) {
        return new BatteryHealthPolicy(version, decimal(emptyVoltage), decimal(fullVoltage),
                decimal(minimumExpected), decimal(spreadLimit), decimal(imbalanceLimit),
                decimal(capacityWeight), decimal(voltageWeight), decimal(imbalanceWeight),
                decimal(growthWeight), goodMinimum, fairMinimum, trendDelta);
    }

    private BatteryHealthCalculator.ChargeInput charge(long id, Instant chargedAt, String capacityCharged,
            List<String> voltages, List<String> resistances) {
        return new BatteryHealthCalculator.ChargeInput(id, chargedAt, decimal(capacityCharged),
                voltages.stream().map(this::decimal).toList(),
                resistances == null ? null : resistances.stream().map(this::decimal).toList());
    }

    private BigDecimal decimal(String value) {
        return new BigDecimal(value);
    }

    private void assertDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                () -> "expected " + expected + " but was " + actual);
    }
}
