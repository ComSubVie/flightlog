# Verify Transient Disabled States by Pausing the Owning Request

A control that disables only during a pending request needs a paused-request browser check that asserts both the pending and settled states.

## What Happened

In FlightLog Bug-T17 run `Bug-T17-20261216-095511`, Evaluator pass 1 returned `revise` because the `/data-transfer` check required `#backup-mode` disabled behavior, and `ADMIN: consistent select controls` only asserted the idle enabled state. `frontend/src/features/dataTransfer/DataTransferView.vue:49` binds `:disabled="mergeBusy && operationKind === 'import'"`. Implementor pass 1 in replacement run `Bug-T17-20261216-1035` extended `frontend/tools/browser-check.mjs` to pause `/api/data-transfers/backup/preview` and `/api/data-transfers/backup/import` with the existing `Fetch.enable` / `Fetch.requestPaused` pattern, assert `#backup-mode.disabled` stays false during preview, becomes true during the pending import, and returns to false after the import settles. Evaluator pass 1 verified the assertions and the passing browser run.

## Takeaway

When a required disabled state is transient during a request, pause that request and assert the pending state, the settled state, and a related operation that must not disable the control. Do not change an implementation binding that is already correct to make the assertion easier.

## History

- 2026-12-16 (FlightLog/Bug-T17, runs `Bug-T17-20261216-095511` and `Bug-T17-20261216-1035`, Evaluator finding F1, Implementor correction, Evaluator pass 1 verification): initial.
