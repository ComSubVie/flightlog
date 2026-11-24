# Method-Specific Browser API Waits

Browser checks for mutations should wait for the intended HTTP method, path, and request sequence rather than treating a GET-only response wait as proof of POST or DELETE completion.

## What Happened

In FlightLog Feature-T22 run `Feature-T22-20261124-1620`, Implementor pass 4 used `waitForApiEvent` in `frontend/tools/browser-check.mjs` to observe the share-revoke DELETE by method, path, and request sequence. Evaluator 4 inspected the retained Chrome/CDP scenario and verified keyboard grant, Cancel with no request start, revoke completion, and focus restoration. The configured browser helper's existing `waitForApiResponses` path-oriented behavior is a separate unresolved issue.

## Takeaway

For POST, PUT, or DELETE journeys, correlate the mutation by HTTP method, path, and sequence, then assert its response and the resulting rendered/persisted state. A GET-only response wait cannot prove that a mutation started or completed; cancellation tests should also observe that no mutation request began.

## History

- 2026-11-24 (FlightLog/Feature-T22, run `Feature-T22-20261124-1620`, Implementor pass 4, Evaluator 4 verification): initial.
