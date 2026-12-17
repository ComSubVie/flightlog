# Lifecycle-Independent Admin Controls in Status-Gated Panels

An administrator action required on a record detail without a lifecycle limit must not sit behind an active-only panel gate.

## What Happened

In FlightLog Feature-T31 run `Feature-T31-20261217-2100`, Evaluator pass 1 finding R1 showed that `frontend/src/features/resources/ResourceDetailView.vue` rendered the `Edit pilot associations` button only inside the panel whose condition required `recordStatus === 'ACTIVE'`, so an `ADMIN` saw no association editor on a retired battery even though the ticket required it on battery detail and the backend allowed association changes for retired batteries. Implementor pass 2 widened the control to every battery detail without rendering an empty panel for non-admin managers, and added retired-battery regressions in `modelPilotSharing.test.ts` and `resourceDetailLayout.test.ts`. Evaluator pass 2 verified the correction.

## Takeaway

When a ticket places an action on a record detail without a lifecycle restriction, keep that action outside status-only visibility gates, or widen the gate for the authorized role without rendering an empty panel for other roles. Add a component regression for a non-active record whenever the view's existing controls are active-only; active-battery coverage alone does not prove it.

## History

- 2026-12-17 (FlightLog/Feature-T31, run `Feature-T31-20261217-2100`, Evaluator pass 1 finding R1, Implementor pass 2 correction, Evaluator pass 2 verification): initial.
