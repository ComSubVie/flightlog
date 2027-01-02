# Method-Specific Browser API Waits

Browser checks for mutations should wait for the intended HTTP method, path, and request sequence rather than treating a GET-only response wait as proof of POST or DELETE completion.

## What Happened

In FlightLog Feature-T22 run `Feature-T22-20261124-1620`, Implementor pass 4 used `waitForApiEvent` in `frontend/tools/browser-check.mjs` to observe the share-revoke DELETE by method, path, and request sequence. Evaluator 4 inspected the retained Chrome/CDP scenario and verified keyboard grant, Cancel with no request start, revoke completion, and focus restoration. The configured browser helper's existing `waitForApiResponses` path-oriented behavior is a separate unresolved issue.

In FlightLog Bug-T35 run `Bug-T35-20270101-0752`, Evaluator pass 1 observed by source inspection in `harness/runs/Bug-T35-20270101-0752/evaluation-1.md` that `waitForApiEvent` in [browser-check.mjs](../frontend/tools/browser-check.mjs:3316) scans the already-recorded `browser.apiEvents` with `findLast`, so a response wait placed after a settled-state wait still sees an earlier response. The request-sequence guard recorded before the triggering action, not the wait order, is what pins the evidence to that action. No failure log was retained for this observation.

## Takeaway

For POST, PUT, or DELETE journeys, correlate the mutation by HTTP method, path, and sequence, then assert its response and the resulting rendered/persisted state. A GET-only response wait cannot prove that a mutation started or completed; cancellation tests should also observe that no mutation request began. When a browser scenario waits for an action's response after a separate settled-state wait, record the API event sequence before the action and require the response sequence to be newer. The wait order alone does not prove that the response followed the action.

## History

- 2026-11-24 (FlightLog/Feature-T22, run `Feature-T22-20261124-1620`, Implementor pass 4, Evaluator 4 verification): initial.
- 2027-01-01 (FlightLog/Bug-T35, run `Bug-T35-20270101-0752`, Evaluator pass 1 source observation, Orchestrator persistence): added the response-wait-after-settled-state sequence rule.
