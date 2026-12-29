# Focus After Clearing Pending Disabled State

A success handler that returns focus to a control disabled while a request is pending must clear the disabled state and wait for the update before focusing it.

## What Happened

In FlightLog Feature-T53 run `Feature-T53-20261229-2314`, the flight creation form's `Copy last flight` button stays disabled while its `GET /api/flights` request is pending and must hold focus after the copy result arrives. `frontend/src/features/resources/ResourceEditor.vue` sets the pending flag to false and awaits `nextTick()` before calling `focus()` on the button; focusing while the button was still disabled left `document.activeElement` on `body`. The `fills the draft, focuses the button, disables only itself while pending, never submits, and saves one reviewed POST` test in `frontend/src/features/resources/ResourceListView.test.ts` asserts the copy button holds focus after settlement and passes in `harness/runs/Feature-T53-20261229-2314/check-7/03-frontend-test.log` exit 0. Evaluator passes 1 and 2 verified the binding and test in `harness/runs/Feature-T53-20261229-2314/evaluation-1.md` and `evaluation-2.md`.

## Takeaway

When a pending request disables the control that must regain focus on completion, clear the pending state and wait for the DOM update before calling `focus()`. Assert `document.activeElement` after settlement in the component test, not only the draft values. This supplements [disabled-control-actionability.md](disabled-control-actionability.md), which covers geometry versus enabledness, and [dialog-open-focus-placement.md](dialog-open-focus-placement.md), which covers focus when a dialog opens.

## History

- 2026-12-30 (FlightLog/Feature-T53, run `Feature-T53-20261229-2314`, Implementor pass 1 candidate verified by Evaluator passes 1 and 2, Orchestrator persistence): initial.
