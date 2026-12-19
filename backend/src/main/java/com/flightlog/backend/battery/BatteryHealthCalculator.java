package com.flightlog.backend.battery;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class BatteryHealthCalculator {
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final MathContext MATH_CONTEXT = MathContext.DECIMAL128;
    private final BatteryHealthPolicy policy;

    public BatteryHealthCalculator(BatteryHealthPolicy policy) {
        this.policy = policy;
    }

    public BatteryHealthResult calculate(BatteryInput input) {
        List<ChargeInput> ordered = new ArrayList<>(input.charges());
        ordered.sort(Comparator.comparing(ChargeInput::chargedAt).thenComparing(ChargeInput::id));
        Map<Long, Integer> scores = new LinkedHashMap<>();
        List<ChargeHealthResult> results = new ArrayList<>();
        ComponentState state = new ComponentState();
        Integer previousScore = null;
        Integer latestScore = null;
        for (ChargeInput charge : ordered) {
            ChargeHealthResult result = calculateCharge(input.capacity(), charge, state);
            if (result.score() == null) {
                continue;
            }
            results.add(result);
            scores.put(charge.id(), result.score());
            previousScore = latestScore;
            latestScore = result.score();
        }
        return buildResult(latestScore, previousScore, scores, results);
    }

    private BatteryHealthResult buildResult(Integer latestScore, Integer previousScore,
            Map<Long, Integer> scores, List<ChargeHealthResult> results) {
        BatteryHealthStatus status = BatteryHealthStatus.UNKNOWN;
        BatteryHealthTrend trend = BatteryHealthTrend.UNKNOWN;
        if (latestScore != null) {
            status = statusFor(latestScore);
            trend = trendFor(latestScore, previousScore);
        }
        return new BatteryHealthResult(latestScore, status, trend,
                Collections.unmodifiableMap(scores), List.copyOf(results), policy.version());
    }

    private ChargeHealthResult calculateCharge(BigDecimal capacity, ChargeInput charge, ComponentState state) {
        List<BigDecimal> scores = new ArrayList<>();
        List<BigDecimal> weights = new ArrayList<>();
        BigDecimal capacityScore = capacityScore(capacity, charge, state);
        addComponent(scores, weights, capacityScore, policy.capacityWeight());
        BigDecimal voltageScore = cellVoltageBalanceScore(charge.cellVoltages());
        addComponent(scores, weights, voltageScore, policy.cellVoltageBalanceWeight());
        ResistanceScores resistance = resistanceScores(charge.cellResistances(), state);
        addComponent(scores, weights, resistance.imbalance(), policy.resistanceImbalanceWeight());
        addComponent(scores, weights, resistance.growth(), policy.resistanceGrowthWeight());
        Integer total = weightedScore(scores, weights);
        return new ChargeHealthResult(charge.id(), total, capacityScore, voltageScore,
                resistance.imbalance(), resistance.growth());
    }

    private BigDecimal capacityScore(BigDecimal capacity, ChargeInput charge, ComponentState state) {
        BigDecimal expected = expectedChargePercent(charge.cellVoltages());
        if (expected == null) {
            return state.capacityScore;
        }
        if (expected.compareTo(policy.minimumExpectedChargePercent()) >= 0) {
            BigDecimal chargeLevel = percentage(charge.capacityCharged(), capacity);
            if (chargeLevel != null) {
                BigDecimal score = clamp(divide(chargeLevel, expected).multiply(HUNDRED));
                state.capacityScore = score;
                return score;
            }
        }
        return state.capacityScore;
    }

    private BigDecimal expectedChargePercent(List<BigDecimal> voltages) {
        BigDecimal mean = mean(voltages);
        if (mean == null) {
            return null;
        }
        BigDecimal span = policy.fullCellVoltage().subtract(policy.emptyCellVoltage());
        if (span.signum() == 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal available = policy.fullCellVoltage().subtract(mean);
        return clamp(divide(available, span).multiply(HUNDRED));
    }

    private BigDecimal cellVoltageBalanceScore(List<BigDecimal> voltages) {
        if (voltages == null || voltages.isEmpty()) {
            return null;
        }
        BigDecimal difference = maximum(voltages).subtract(minimum(voltages));
        BigDecimal penalty = divide(difference, policy.voltageSpreadLimit());
        return clamp(BigDecimal.ONE.subtract(penalty).multiply(HUNDRED));
    }

    private ResistanceScores resistanceScores(List<BigDecimal> resistances, ComponentState state) {
        List<BigDecimal> values = resistances;
        if (values != null && !values.isEmpty()) {
            updateResistanceScores(values, state);
        }
        return new ResistanceScores(state.resistanceImbalanceScore, state.resistanceGrowthScore);
    }

    private void updateResistanceScores(List<BigDecimal> resistances, ComponentState state) {
        BigDecimal mean = mean(resistances);
        if (mean == null || mean.signum() <= 0) {
            return;
        }
        if (state.baselineResistanceMean == null) {
            state.baselineResistanceMean = mean;
        }
        BigDecimal difference = maximum(resistances).subtract(minimum(resistances));
        BigDecimal imbalance = divide(difference, mean).multiply(HUNDRED);
        BigDecimal imbalancePenalty = divide(imbalance, policy.resistanceImbalanceLimit());
        state.resistanceImbalanceScore = clamp(
                BigDecimal.ONE.subtract(imbalancePenalty).multiply(HUNDRED));
        state.resistanceGrowthScore = clamp(divide(
                state.baselineResistanceMean.multiply(HUNDRED), mean));
    }

    private void addComponent(List<BigDecimal> scores, List<BigDecimal> weights, BigDecimal score,
            BigDecimal weight) {
        if (score != null) {
            scores.add(score);
            weights.add(weight);
        }
    }

    private Integer weightedScore(List<BigDecimal> scores, List<BigDecimal> weights) {
        BigDecimal weightTotal = BigDecimal.ZERO;
        BigDecimal weightedTotal = BigDecimal.ZERO;
        for (int index = 0; index < scores.size(); index++) {
            weightTotal = weightTotal.add(weights.get(index));
            weightedTotal = weightedTotal.add(scores.get(index).multiply(weights.get(index)));
        }
        if (weightTotal.signum() <= 0) {
            return null;
        }
        BigDecimal average = clamp(divide(weightedTotal, weightTotal));
        return average.setScale(0, RoundingMode.HALF_UP).intValueExact();
    }

    private BatteryHealthStatus statusFor(int score) {
        if (score >= policy.goodMinimumScore()) {
            return BatteryHealthStatus.GOOD;
        }
        if (score >= policy.fairMinimumScore()) {
            return BatteryHealthStatus.FAIR;
        }
        return BatteryHealthStatus.POOR;
    }

    private BatteryHealthTrend trendFor(int latest, Integer previous) {
        if (previous == null) {
            return BatteryHealthTrend.UNKNOWN;
        }
        int change = latest - previous;
        if (change >= policy.trendDelta()) {
            return BatteryHealthTrend.IMPROVING;
        }
        if (change <= -policy.trendDelta()) {
            return BatteryHealthTrend.DECLINING;
        }
        return BatteryHealthTrend.STABLE;
    }

    private static BigDecimal percentage(BigDecimal value, BigDecimal total) {
        if (value == null || total == null || total.signum() == 0) {
            return null;
        }
        return divide(value, total).multiply(HUNDRED);
    }

    private static BigDecimal mean(List<BigDecimal> values) {
        if (values == null || values.isEmpty()) {
            return null;
        }
        BigDecimal total = BigDecimal.ZERO;
        for (BigDecimal value : values) {
            total = total.add(value);
        }
        return divide(total, BigDecimal.valueOf(values.size()));
    }

    private static BigDecimal minimum(List<BigDecimal> values) {
        return values.stream().min(Comparator.naturalOrder()).orElseThrow();
    }

    private static BigDecimal maximum(List<BigDecimal> values) {
        return values.stream().max(Comparator.naturalOrder()).orElseThrow();
    }

    private static BigDecimal divide(BigDecimal numerator, BigDecimal denominator) {
        return numerator.divide(denominator, MATH_CONTEXT);
    }

    private static BigDecimal clamp(BigDecimal value) {
        if (value.signum() < 0) {
            return BigDecimal.ZERO;
        }
        if (value.compareTo(HUNDRED) > 0) {
            return HUNDRED;
        }
        return value;
    }

    public record BatteryInput(BigDecimal capacity, List<ChargeInput> charges) {
    }

    public record ChargeInput(Long id, Instant chargedAt, BigDecimal capacityCharged,
            List<BigDecimal> cellVoltages, List<BigDecimal> cellResistances) {
    }

    public record ChargeHealthResult(Long id, Integer score, BigDecimal capacityHealthScore,
            BigDecimal cellVoltageBalanceScore, BigDecimal resistanceImbalanceScore,
            BigDecimal resistanceGrowthScore) {
    }

    public record BatteryHealthResult(Integer score, BatteryHealthStatus status, BatteryHealthTrend trend,
            Map<Long, Integer> chargeScores, List<ChargeHealthResult> chargeResults, int algorithmVersion) {
    }

    private record ResistanceScores(BigDecimal imbalance, BigDecimal growth) {
    }

    private static final class ComponentState {
        private BigDecimal capacityScore;
        private BigDecimal baselineResistanceMean;
        private BigDecimal resistanceImbalanceScore;
        private BigDecimal resistanceGrowthScore;
    }
}
