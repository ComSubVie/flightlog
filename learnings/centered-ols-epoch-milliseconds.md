# Centered OLS for Epoch-Millisecond Series

Compute ordinary least squares trendlines with centered `x` and `y` values so large offsets such as epoch milliseconds do not erase precision.

## What Happened

In FlightLog Feature-T34 run `Feature-T34-20261219-135010`, Evaluator pass 1 found that `linearTrendline` in `frontend/src/features/batteries/batteryHealth.ts` accumulated ordinary least squares sums from raw epoch-millisecond `x` values and lost most significant digits in `count * sumXX - sumX * sumX` and the intercept. The probe at `harness/runs/Feature-T34-20261219-135010/evidence/trendline-precision-probe.txt` showed wrong endpoints for one-minute and one-second spacing and a `null` result for one-millisecond distinct `x` values. Implementor pass 2 centered `x` and `y` before the sums and derived the endpoints from the centered line. The regression test `computes stable trendlines for closely spaced epoch time series` in `frontend/src/features/batteries/batteryHealth.test.ts` covers 60,000, 1,000, and 1 millisecond deltas and equal-instant omission. The pass 2 probe at `harness/runs/Feature-T34-20261219-135010/evidence/trendline-precision-probe-pass2.txt` shows exact slopes and endpoints, and Evaluator pass 2 accepted the fix.

## Takeaway

For ordinary least squares on time series or other large-offset numeric domains, subtract the mean `x` and mean `y` before accumulating the sums, or use an equivalent stable covariance form, and derive the start and end points from the centered line. Keep finite guards and the rule to omit a trendline when fewer than two points or fewer than two distinct `x` values exist. Add regression tests with closely spaced `x` values alongside the equal-`x` omission case.

## History

- 2026-12-19 (FlightLog/Feature-T34, run `Feature-T34-20261219-135010`, Evaluator pass 1 finding, Implementor pass 2 fix, Evaluator pass 2 verification): initial.
