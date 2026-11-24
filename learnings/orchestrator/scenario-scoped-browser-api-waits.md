# Scenario-Scoped Browser API Waits

Bound browser scenario waits to the requests and observable state the scenario actually requires, while retaining per-request diagnostics for unresolved failures.

## What Happened

In FlightLog Feature-T22 run `Feature-T22-20261124-1620`, Evaluator 4 found that `waitForApiResponses` in `frontend/tools/browser-check.mjs` checks every post-start in-flight API request, even when a scenario supplies a narrower set of expected paths. A failed share-keyboard journey reported no missing map paths but remained blocked by an in-flight `GET /api/flights`. The code predicate is verified; the failure's initiator, eventual response/cancellation, console context, and root cause were not retained or established. Separate 403 and CDP interception failures also remain unclassified and are not attributed to the same cause.

## Takeaway

Correlate a scenario's wait to its relevant request methods/paths and observable UI state, not unrelated global in-flight traffic. Preserve bounded timeouts and enough per-request method, path, sequence, initiator, completion/status, and console context to diagnose failures. A later successful retry does not explain or erase an earlier failure; do not infer its cause without retained evidence.

## History

- 2026-11-24 (FlightLog/Feature-T22, run `Feature-T22-20261124-1620`, Evaluator 4 discovery, independently confirmed by Orchestrator): initial.
