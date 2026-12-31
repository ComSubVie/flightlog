# Bulk Provider Backfill Validation Skip

When a bulk provider backfill merges provider values into stored records, catch the shared domain validation error around the normalize step and skip that record so the run continues without a partial write or an audit entry.

## What Happened

In FlightLog Bug-T33 run `Bug-T33-20261231-2356`, [FlightWeatherBackfillService.java](../backend/src/main/java/com/flightlog/backend/flight/FlightWeatherBackfillService.java) fills missing flight weather measurements from GeoSphere Austria suggestions. A provider observation can contain a syntactically valid number that violates a [FlightContext.java](../backend/src/main/java/com/flightlog/backend/flight/FlightContext.java) rule, such as a temperature outside -100 through 100 degrees Celsius or a negative wind speed. `BackfillUpdater.update` now passes the merged values through a private `normalize` helper that returns `null` when `FlightContext.normalize` throws `ApiException`, and returns `false` before `flight.setFlightContext`, `flightRepository.save`, and the `FLIGHT_CORRECTED` audit call. `apply()` already counts a `false` update as skipped, so the run continues and `attemptedCount` stays equal to `updatedCount` plus `skippedCount`. [FlightWeatherBackfillApiTest.java](../backend/src/test/java/com/flightlog/backend/FlightWeatherBackfillApiTest.java:295) proves the one-run skip, the no-partial-fill case, the allowed boundary value, and the later valid update; the backend suite passed in `harness/runs/Bug-T33-20261231-2356/check-2/02-backend-test.log` (exit 0), and Evaluator pass 1 verified the source and test in `harness/runs/Bug-T33-20261231-2356/evaluation-1.md`.

## Takeaway

For a bulk update whose merged values must satisfy a shared domain validator, put the validator call behind a small helper that turns its domain validation exception into a skipped result inside the per-record update. Return before any write or audit call so a record is skipped completely even when one suggested field is valid. Keep the catch limited to the validation exception, or its domain type, so persistence and audit failures still surface. This supplements the owning backend specification and does not replace it.

## History

- 2027-01-01 (FlightLog/Bug-T33, run `Bug-T33-20261231-2356`, Implementor pass 1 candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
