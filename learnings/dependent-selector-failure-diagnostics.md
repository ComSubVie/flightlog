# Dependent Selector Failure Diagnostics

Selector readiness diagnostics must carry prerequisite context through the actual consuming operation.

## What Happened

In FlightLog Dev-T8 run `Dev-T8-20261121-1426`, Evaluators 2 and 3 found that a selector helper could report readiness and pilot state while the actual flight-creation consumer dropped that context. `frontend/tools/browser-check.mjs` now passes pilot context through `createFlightThroughUi`, `selectOption` and `waitForSelector`; the caller-level regression in `frontend/tools/user-guide.node-test.mjs` checks loading, missing and ambiguous cases without dispatching model-selection events.

## Takeaway

For dependent browser selectors, report the final selector presence, enabled and match state alongside relevant visible prerequisite and loading state. Test context propagation and no-selection behavior through the actual consumer, not only the polling helper.

## History

- 2026-11-21 (FlightLog/Dev-T8, run `Dev-T8-20261121-1426`, Evaluators and Implementors): initial.
