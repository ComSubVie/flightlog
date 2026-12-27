# Pager Focus Retention Across Reload

A paginated list that hides its pager while loading detaches the focused page button, so focus falls to `document.body` unless the pager restores it after remount.

## What Happened

In FlightLog Feature-T48 run `Feature-T48-20261227-1421`, `frontend/src/features/resources/ResourceListView.vue:216` renders `PaginationBar` only while `!busy`, so activating a numbered page control with Enter unmounted the focused button during the reload and focus fell to `document.body`. `frontend/src/components/PaginationBar.vue` added a bounded (3 s) module-level pending focus intent that focuses an enabled pager control after a `.pager` reports the new current-page label. The `pagination-page-numbers` scenario in `frontend/tools/browser-check.mjs` drives a real-CDP Tab and Enter activation, asserts that the observed `document.activeElement` before Enter is the `Page <n>` button, and asserts that focus after the reload stays on a pager control and not on `document.body`. Evaluator pass 1 verified the source and the retained passing logs `harness/runs/Feature-T48-20261227-1421/check-2/01-profile-1.log` and `harness/runs/Feature-T48-20261227-1421/check-3/01-profile-1.log` (exit 0) in `harness/runs/Feature-T48-20261227-1421/evaluation-1.md`.

## Takeaway

When a shared pager unmounts while a page loads, keep a bounded pending focus intent outside component setup and restore focus to an enabled pager control after the remount and new current-page state render. Matching the pager by its current-page label can select the wrong pager on a view that renders two pagers with the same current page (for example `UserManagementView`), so a surface that must retain focus needs a per-pager identity.

## History

- 2026-12-27 (FlightLog/Feature-T48, run `Feature-T48-20261227-1421`, Implementor candidate verified by Evaluator pass 1): initial.
