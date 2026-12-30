# Prove an Update-Time Recheck with a Stub Provider Callback

A stub provider callback that changes the stored record during the provider request proves that an update rechecks current values before merging, rather than trusting an earlier snapshot.

## What Happened

In FlightLog Feature-T62 run `Feature-T62-20261230-2222`, [FlightWeatherBackfillApiTest.java](../backend/src/test/java/com/flightlog/backend/FlightWeatherBackfillApiTest.java:310) tests the backfill's update-time recheck by installing a stub observation callback that writes a new `wind_speed_kmh` value for one candidate and fills an originally missing field for another while the backfill request is in flight. The passing `applyRechecksCurrentValuesBeforeUpdateAndSkipsFlightsWithNoRemainingMissingField` test asserts the mid-run value is preserved, a flight with no remaining missing field is skipped without an audit, and the counts and audits match. The backend suite passed in `harness/runs/Feature-T62-20261230-2222/check-2/05-backend-test.log` (exit 0). Evaluator pass 1 verified the source and the retained test result in `harness/runs/Feature-T62-20261230-2222/evaluation-1.md` and recommended recording the pattern.

## Takeaway

When a bulk update must recheck stored values before each write, drive the mutation from a stub provider callback during the per-record provider request rather than editing the row before the run. That timing proves the locked transaction re-reads current state and fills only still-null fields, and lets one test distinguish preserved concurrent values from skipped no-op records. Keep the test's assertions on exact stored values, audit counts, and response counts so a snapshot-only implementation fails.

## History

- 2026-12-30 (FlightLog/Feature-T62, run `Feature-T62-20261230-2222`, Evaluator pass 1 discovery verified by Orchestrator against the source and retained check-2 log): initial.
