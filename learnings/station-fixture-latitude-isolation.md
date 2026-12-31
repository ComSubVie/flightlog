# Isolate Local-Stub Station Fixtures by Latitude

New local-stub station fixtures must use distinct coordinates from existing fixture airfields and stations so nearest-station selection for existing scenarios does not change.

## What Happened

In FlightLog Feature-T63 run `Feature-T63-20261231-1333`, the prior-run Implementor pass 1 in `harness/runs/Feature-T63-20261231-0058/handoff-1.md` recorded that adding a local-stub station near an existing fixture airfield can change nearest-station selection for existing scenarios because equal longitude deltas can differ at floating-point precision. [WeatherSuggestionApiTest.java](../backend/src/test/java/com/flightlog/backend/WeatherSuggestionApiTest.java:705) groups its local-stub stations and airfields by latitude (47.0 and 48.0) so each scenario's nearest station stays unique. The development observation was not retained as a failure, so this is a verified fixture practice only. Evaluator pass 2 verified the fixture arrangement and the passing backend suite in `harness/runs/Feature-T63-20261231-1333/evidence/evaluator-2/backend-test.log` (exit 0).

## Takeaway

For nearest-station or other coordinate-selection tests with a local HTTP stub, place each new fixture station and its airfield at a latitude distinct from the fixtures of other scenarios, and keep tie-prone stations on different longitudes only within the same scenario. Confirm the existing scenarios still select their intended station after adding fixtures.

## History

- 2026-12-31 (FlightLog/Feature-T63, run `Feature-T63-20261231-1333`, prior-run Implementor pass 1 candidate verified by Evaluator pass 2, Orchestrator persistence): initial.
