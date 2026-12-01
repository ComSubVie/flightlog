# Stable Focus After Empty-State Creation

When a list refresh can remove an empty-state create trigger, restore focus to a stable control and test save and discard after detachment.

## What Happened

In FlightLog Bug-T10 run `Bug-T10-20261130-1543`, Evaluator pass 1 found that closing an editor after a successful create could attempt to focus the stored “Add first” button after the list refresh detached it. Implementor pass 2 changed `frontend/src/features/resources/ResourceListView.vue:322-325` to focus the persistent header Add control and added deferred-refresh save and cancel regressions in `frontend/src/features/resources/airfieldCoordinates.test.ts:82-148`; Evaluators 2 and 3 independently verified the detached-invoker, refreshed-list, focus, and discard behavior.

## Takeaway

When closing a create dialog can refresh the list, prefer a persistent focus target over a saved DOM invoker that may be removed. Test both successful save during a deferred refresh and cancel/discard, including focus after the refreshed row appears.

## History

- 2026-12-01 (FlightLog/Bug-T10, run `Bug-T10-20261130-1543`, discovered by Evaluator pass 1, implemented by Implementor pass 2, independently verified by Evaluators 2 and 3): initial.
