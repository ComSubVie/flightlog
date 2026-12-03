# UI Mutation Readiness Requires Rendered State

A selected option can satisfy row-wide text checks before a persisted relationship is rendered, so browser checks must assert the post-refresh relationship.

## What Happened

In FlightLog Feature-T16 run `Feature-T16-20261119-1454`, the manager assignment capture's row-wide text predicate could match a selected `<option>` before the assignment chip reflected the completed write. `UserManagementView.vue` refreshes its data after assignment and `AsyncState.vue` removes rows while loading. Evaluator 3 verified the correction in `frontend/tools/browser-check.mjs` and the fresh complete `make user-guide` journey.

## Takeaway

For browser checks after a mutation, wait for the successful mutation and relevant data refresh, then assert the exact persisted relationship in its rendered target. Do not treat selected-option text as proof of the saved association; require a unique visible target after loading has settled.

## History

- 2026-11-19 (FlightLog/Feature-T16, run `Feature-T16-20261119-1454`, Implementor and Evaluator pass 3): initial.
