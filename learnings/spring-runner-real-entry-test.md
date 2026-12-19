# Test Spring runners through their real entry arguments

A Spring `ApplicationRunner` should be tested with a non-null mocked `ApplicationArguments` so the shipped startup path is exercised instead of a null-only branch.

## What Happened

In FlightLog Feature-T35 run `Feature-T35-20261219-1850`, `BatteryHealthBackfill.run(null)` exercised a bypass branch that Spring never calls with a null `ApplicationArguments`, leaving the production startup path unproven. Replacement run `Feature-T35-20261219-2105` removed the null branch from `backend/src/main/java/com/flightlog/backend/battery/BatteryHealthBackfill.java:18-22` and updated `backend/src/test/java/com/flightlog/backend/BatteryHealthScoreApiTest.java:206,239` to call `backfill.run(Mockito.mock(ApplicationArguments.class))` twice, asserting startup recalculation, untouched-row preservation, and idempotence. Replacement Evaluator pass 1 accepted the evidence.

## Takeaway

Call a Spring `ApplicationRunner` from tests with a non-null mocked `ApplicationArguments` and assert the behavior of the entry point production uses. Avoid relying on `run(null)` as proof of startup behavior when production may branch on the argument.

## History

- 2026-12-19 (FlightLog/Feature-T35, run `Feature-T35-20261219-2105`, Implementor candidate verified by replacement Evaluator pass 1): initial addition.
