# Query-String Decimal Parse Overflow

A regex-validated decimal query parameter can still throw from `BigDecimal` construction, so catch the parse failure into the standard error path and test exponent-overflow tokens.

## What Happened

In FlightLog Feature-T42 run `Feature-T42-20261223-1428`, `ModelService.ModelFilters.parseWeightGrams` in [ModelService.java:244](../backend/src/main/java/com/flightlog/backend/model/ModelService.java:244) matched decimal text with an optional exponent and then called `new BigDecimal(trimmed)` without a catch. Evaluator pass 1 found that the accepted tokens `1e9999999999`, `1.5e-2147483647`, `1e-2147483648`, and `1.0e99999999999` matched the regular expression but threw `NumberFormatException` in Java 25 (`Exponent overflow` and `Too many nonzero exponent digits`); the probe is retained at `harness/runs/Feature-T42-20261223-1428/evidence/evaluation-1-weight-exponent-probe.txt` and the finding is in `harness/runs/Feature-T42-20261223-1428/evaluation-1.md`. `ApiExceptionHandler` maps only `ApiException`, so an uncaught `NumberFormatException` would have produced HTTP `500` instead of the required standard `400` `ApiErrorResponse`. Implementor pass 2 wrapped the constructor in `try`/`catch (NumberFormatException)` and routed it to `invalidWeight(field)`, and `ModelFilterApiTest.modelListValidatesAndAppliesSizeAndWeightBounds` in [ModelFilterApiTest.java:208](../backend/src/test/java/com/flightlog/backend/ModelFilterApiTest.java:208) tests both `minWeightGrams` and `maxWeightGrams` with all four tokens, asserting the standard `400` shape and the matching `fieldErrors` key. Evaluator pass 2 verified the fix in `harness/runs/Feature-T42-20261223-1428/evaluation-2.md` against `harness/runs/Feature-T42-20261223-1428/check-4/04-backend-test.log` (exit 0) and its independent backend rerun.

## Takeaway

When a query parameter is bound as `String` and validated with a regular expression before numeric construction, catch the numeric constructor's `NumberFormatException` into the standard `400` error path or bound the accepted grammar. Add public tests for exponent-overflow tokens on both minimum and maximum bounds, and assert the standard error shape and the matching field-error key so the rejection cause is distinguishable.

## History

- 2026-12-23 (FlightLog/Feature-T42, run `Feature-T42-20261223-1428`, Evaluator pass 1 discovery, Implementor pass 2 fix, Evaluator pass 2 verification): initial.
