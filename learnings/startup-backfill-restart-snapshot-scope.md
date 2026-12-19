# Startup backfill scope versus restart snapshots

A startup backfill that changes persisted business columns must check existing restart business-state snapshot tests and execution-profile boundaries before it promises to recalculate every missing row.

## What Happened

In FlightLog Feature-T35 run `Feature-T35-20261219-1850`, the Evaluator found that startup `BatteryHealthBackfill` skipped fully untouched rows while the ticket required recalculating every missing or outdated row. Recalculating those rows would change health columns and JPA `version` values for records seeded by `backend/src/test/java/com/flightlog/backend/TransferIdentityBackfillTest.java:82-94`, a full-table restart snapshot outside the execution profile. The owner chose option A in `harness/runs/Feature-T35-20261219-1850/human-acceptance-2.md`; the ticket records the dated Product-owner decision, and replacement run `Feature-T35-20261219-2105` verified the narrower scope in `BatteryHealthRecalculator.recalculateStartupOutdated` (`backend/src/main/java/com/flightlog/backend/battery/BatteryHealthRecalculator.java:70-79,143`), `docs/SPEC.md:59`, `backend/SPEC.md:72`, and `backend/DEV-GUIDELINES.md:101`. `BatteryHealthScoreApiTest#backfillCalculatesLegacyAndOutdatedRowsAndIsIdempotent` proves V7-marked and stored-health rows recalculate, fully untouched post-V7 rows stay null, and a second startup run changes no versions.

## Takeaway

Before specifying or implementing a startup backfill that mutates persisted columns, inspect restart business-state snapshot tests and the execution profile. If a snapshot test outside the profile would fail, scope the startup backfill to rows with stored metadata or a legacy marker, record the owner decision in the authoritative ticket first, align every SPEC and developer-guide statement, remove dead argument branches, and test the real startup entry with recalculated, skipped/untouched, and second-run idempotent row classes.

## History

- 2026-12-19 (FlightLog/Feature-T35, runs `Feature-T35-20261219-1850` and `Feature-T35-20261219-2105`, Evaluator pass 1 candidate and Implementor candidates verified by replacement Evaluator pass 1): initial addition.
