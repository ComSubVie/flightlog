# Migration Preservation Fixture Evidence

Migration regressions need representative pre-migration records and explicit checks for fields and relationships promised to survive.

## What Happened

In FlightLog Feature-T21 run `Feature-T21-20261124-0951`, the Evaluator identified incomplete preservation evidence, and the Implementor strengthened `backend/src/test/java/com/flightlog/backend/AirfieldPrivacyMigrationTest.java`. The Evaluator verified a populated old-schema fixture and checks for preserved identity, fields and flight relationship; the ticket run failed on a separate regression-evidence gap.

## Takeaway

Seed a genuine old-schema fixture with populated values and related records, then assert each promised preserved value and edge after migration alongside the new defaults. An empty or sparse fixture cannot establish preservation.

## History

- 2026-11-24 (FlightLog/Feature-T21, run `Feature-T21-20261124-0951`, Evaluator discovery and Implementor correction): initial.
