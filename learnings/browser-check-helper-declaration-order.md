# Browser-Check Helper Declaration Order

Helpers called by sequentially registered browser-check scenarios must be hoisted function declarations or initialized before the first scenario runs.

## What Happened

In FlightLog Feature-T29 run `Feature-T29-20261216-113802`, Implementor pass 1 added a shared helper in `frontend/tools/browser-check.mjs` as a `const` arrow function after earlier scenario registration calls. The sequential `await scenario(...)` calls execute each callback immediately, so an earlier scenario called the helper before its initialization and failed with `Cannot access 'assertFlightsRegisterWithoutTransferControls' before initialization`. The retained failure is `harness/runs/Feature-T29-20261216-113802/check-1/11-profile-4.log`. Replacing the helper with a hoisted `async function` declaration fixed the failure; `check-2` and the fresh Evaluator `check-3` passed all 57 browser scenarios.

## Takeaway

In `frontend/tools/browser-check.mjs`, treat each `await scenario(...)` call as immediate execution. Declare helpers used by scenarios as hoisted function declarations or define them before the first scenario call. A late-initialized `const` or `let` arrow helper causes a runtime temporal-dead-zone error during the browser run even when typecheck and lint pass.

## History

- 2026-12-16 (FlightLog/Feature-T29, run `Feature-T29-20261216-113802`, Implementor candidate verified by Evaluator pass 1): initial.
