# Java Map.of Entry Limit in Exact-Inventory Test Maps

`Map.of` accepts at most 10 key-value pairs, so an exact-inventory test map that grows past 10 entries needs `Map.ofEntries`.

## What Happened

In FlightLog Feature-T57 continuation run `Feature-T57-20261230-1539` pass 1 (commit `cf9739134c64d2e80326e8574ee49388324090bd`), adding the required `search` entry to the exact `GET /api/flights` OpenAPI query-parameter name-to-type map in [FlightLogApiIntegrationTest.java](../backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java) made the map 11 entries, which `Map.of` cannot express. The test now uses `Map.ofEntries(Map.entry(...))` with every existing entry unchanged; the backend suite passed (`harness/runs/Feature-T57-20261230-1539/evidence/evaluator-1/02-backend-test.log`, exit 0), and Evaluator pass 1 verified the source.

## Takeaway

`Map.of` accepts at most 10 key-value pairs. When an exact-inventory test map grows past 10 entries, switch to `Map.ofEntries(Map.entry(...))` and keep every existing entry; do not drop or combine entries to stay under the limit.

## History

- 2026-12-30 (FlightLog/Feature-T57, run `Feature-T57-20261230-1539`, Implementor pass 1 candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
