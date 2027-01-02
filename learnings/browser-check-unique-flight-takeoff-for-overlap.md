# Browser-Check Flight Scenarios Need a Unique Takeoff Time

A late browser-check scenario that creates a flight can hit a same-model overlap when it reuses a helper's relative takeoff time; give the scenario its own deterministic non-overlapping `takeoffAt`.

## What Happened

In FlightLog Feature-T51 run `Feature-T51-20261229-1930`, the new `flight-context-admin` scenario in [browser-check.mjs](../frontend/tools/browser-check.mjs:46122) creates a synthetic flight. Its first run used a relative takeoff time helper and failed with a `409 /api/flights` overlap response, as retained at line 89 of `harness/runs/Feature-T51-20261229-1930/evidence/frontend-browser-check-failed-overlap.log` (`The aircraft model is already flying during this interval`). The scenario now sends the explicit `takeoffAt: "2035-06-15T12:00:00Z"` and the final browser run passes every scenario including `ADMIN: flight-context-admin`. Evaluator pass 1 verified the failure log, the scenario value, and the final passing log in `harness/runs/Feature-T51-20261229-1930/evidence/evaluator-1/`.

## Takeaway

In a shared-state browser-check suite, a flight-creation scenario that runs after other scenarios needs an explicit, unique interval that no earlier seeded or synthetic flight uses. A relative helper time is not deterministic across scenario order and shared data.

## History

- 2026-12-29 (FlightLog/Feature-T51, run `Feature-T51-20261229-1930`, Implementor pass 1 candidate verified by Evaluator pass 1 and independently checked by Orchestrator): initial.
