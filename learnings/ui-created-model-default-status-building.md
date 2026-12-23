# UI-Created Model Default Status Is Building

A model created through the UI form starts with status `BUILDING`, so a browser journey that asserts the header status badge before an explicit transition must expect `Building`, not a seeded example status.

## What Happened

In FlightLog Feature-T43 run `Feature-T43-20261223-1609`, the Implementor's check attempt 1 failed in the `PILOT` `model create, edit, and status` scenario because the created model badge showed `Status: Building` while the scenario expected `Status: Ready`. `frontend/src/features/resources/ResourceEditor.vue` initializes the create-form status to `BUILDING` at the form state near line 342 and the reset near line 470, while the synthetic guide drone example reports `statusLabel: "Ready"` in `frontend/tools/browser-check.mjs:326`. The retained failure is `harness/runs/Feature-T43-20261223-1609/check-1/02-profile-1.log` (exit 1), and the Evaluator verified the sources in `harness/runs/Feature-T43-20261223-1609/evaluation-1.md`.

## Takeaway

A browser journey that asserts a model's rendered status before an explicit status transition must expect the create-form default `Building`; seed example statuses do not apply to UI-created records. Assert the `Ready` status badge after the scenario performs its status change.

## History

- 2026-12-23 (FlightLog/Feature-T43, run `Feature-T43-20261223-1609`, Implementor candidate verified by Evaluator): initial.
