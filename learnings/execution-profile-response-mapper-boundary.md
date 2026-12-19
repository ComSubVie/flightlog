# Execution-profile response mapper boundary

When an execution profile excludes the mapper that builds a response record, do not pass a new field by changing an entity getter's runtime type and adding an untyped varargs constructor.

## What Happened

In FlightLog Feature-T35, `BatteryHealthService.java` constructs `ChargeResponse` but was outside the execution profile. The implementation recovered the new `healthScore` by making `Charge.getCellVoltages()` return a package-private `ScoredVoltages` list carrying the score (`backend/src/main/java/com/flightlog/backend/battery/Charge.java:73-78,110-133`) and adding an untyped `Object...` constructor to `ChargeResponse` (`backend/src/main/java/com/flightlog/backend/battery/ChargeResponse.java:20-36`). Evaluator pass 1 of run `Feature-T35-20261219-1850` and replacement Evaluator pass 1 of run `Feature-T35-20261219-2105` verified the behavior but noted the hidden channel is fragile.

## Takeaway

When an execution profile excludes an existing response mapper, declare the mapper path in the profile or use an allowed adapter instead of altering an entity getter's runtime type and accepting untyped varargs in a response constructor. Remove such a carrier when a later profile change allows passing `charge.getHealthScore()` directly.

## History

- 2026-12-19 (FlightLog/Feature-T35, runs `Feature-T35-20261219-1850` and `Feature-T35-20261219-2105`, Evaluator pass 1 candidate verified by replacement Evaluator pass 1): initial addition.
