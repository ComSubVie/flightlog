# Exact Decimal API Semantics

When decimal values are accepted with meaningful scale, verify arithmetic, persistence and generated-schema behavior at exact boundaries.

## What Happened

In FlightLog Feature-T6 run `Feature-T6-20261116-1438`, independent review found binary floating-point sums could reject an inclusive boundary, database numeric scale could silently round accepted guide/weight values, and API responses alone did not prove stored values survived reload. The final implementation uses scaled-coefficient combination arithmetic and converter-backed text persistence for the exact-decimal fields; public HTTP, later-reload and numeric-column upgrade tests cover values such as `0.1 + 0.2`, `0.015`, and `0.0000001`.

## Takeaway

Test exact decimal boundaries without arbitrary tolerances, then compare accepted mutation values with later public reloads. If exact scale is part of the contract and SQL numeric operations are unnecessary, evaluate text-backed decimal persistence with an upgrade regression from the existing numeric representation; do not generalize this storage choice to unrelated numeric fields.

## History

- 2026-11-17 (FlightLog/Feature-T6, run `Feature-T6-20261116-1438`, discovered by Evaluators and implemented by Implementors): initial.
