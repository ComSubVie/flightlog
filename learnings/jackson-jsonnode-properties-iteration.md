# Iterate JsonNode Object Entries With properties()

In Jackson 2.21 test code, iterate `JsonNode` object entries with `properties()` instead of the deprecated `fields()`.

## What Happened

In FlightLog Feature-T59 run `Feature-T59-20261231-1459`, pass 2 commit `96c3e1ce9de0cbdf8f59427d14e59f335dde52a5` changed the new shape and map helpers in [SavedViewApiTest.java](../backend/src/test/java/com/flightlog/backend/SavedViewApiTest.java:608) and [SavedViewApiTest.java](../backend/src/test/java/com/flightlog/backend/SavedViewApiTest.java:656) to iterate object entries with `properties()` instead of `fields()`. The project takes `jackson-databind` from the Spring Boot 4.2.1 BOM, which resolves Jackson 2.21.x; the backend suite compiled and passed in `harness/runs/Feature-T59-20261231-1459/check-5/05-backend-test.log` (exit 0). Evaluator pass 2 verified the API choice and noted that other existing tests still use `fields()` (`harness/runs/Feature-T59-20261231-1459/evaluation-2.md`).

## Takeaway

In new or changed test code on this Jackson version, iterate `JsonNode` object entries with `properties()` and use `fieldNames()` where only names are needed, instead of adding deprecated `fields()` calls. Leave unrelated existing `fields()` calls unchanged unless a ticket covers them.

## History

- 2026-12-31 (FlightLog/Feature-T59, run `Feature-T59-20261231-1459`, Implementor pass 2 candidate verified by Evaluator pass 2, Orchestrator persistence): initial.
