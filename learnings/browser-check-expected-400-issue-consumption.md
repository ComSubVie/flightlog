# Browser-Check Intentional 400 Issue Consumption

A browser-check scenario that expects a `400` response must remove the exact `"400 <path>"` entry from the scenario `issues` list, or the scenario wrapper fails after its assertions pass.

## What Happened

In FlightLog Feature-T51 run `Feature-T51-20261229-1930`, the new `flight-context-admin` scenario in [browser-check.mjs](../frontend/tools/browser-check.mjs:45634) intentionally submits a `motorRunTimeSeconds` value greater than the duration and asserts the `400` response. The first full browser run failed at line 89 of `harness/runs/Feature-T51-20261229-1930/evidence/frontend-browser-check-failed-expected-400.log` with `Dependent request or page error: 400 /api/flights/129` even though the scenario assertions had passed. The scenario now computes `expectedInvalidIssue = \`400 /api/flights/${flightId}\``, checks that `issues.indexOf(expectedInvalidIssue)`is present, and removes that exact entry with`issues.splice`; the final retained browser log reports `ADMIN: flight-context-admin: PASS`. Evaluator pass 1 verified the retained failure log, the scenario code, and the final passing log in `harness/runs/Feature-T51-20261229-1930/evidence/evaluator-1/`.

## Takeaway

When a browser-check scenario must verify a rejected request, consume the exact issue string the scenario wrapper records for that response after checking that it was recorded. Removing a different or partial string leaves the wrapper failure in place, and skipping the presence check could hide an unexpected response path.

## History

- 2026-12-29 (FlightLog/Feature-T51, run `Feature-T51-20261229-1930`, Implementor pass 1 candidate verified by Evaluator pass 1 and independently checked by Orchestrator): initial.
