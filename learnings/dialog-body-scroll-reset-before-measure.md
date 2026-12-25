# Reset Dialog Body Scroll Before Measuring Modal Content

A modal with its own scrolling body needs both the dialog and the inner body scroll position reset before geometry or focus measurements.

## What Happened

In FlightLog Feature-T28 run `Feature-T28-20261216-072655`, after a tall detail edit modal had scrolled its own `.modal-body`, the shared `checkDialogContent` helper in `frontend/tools/browser-check.mjs` reset `dialog.scrollTop` when scrolling a modal body. Feature-T28 run `Feature-T28-20261216-0911` and its Evaluator verified that the helper now resets both the dialog and its `.modal-body` scroll position before re-measuring the title and first field (`frontend/tools/browser-check.mjs:18305-18309`), with the detail modal scenario also resetting the body (`frontend/tools/browser-check.mjs:34332`) and `ADMIN: resource-detail-dialogs` passing. Related rules are in `frontend/src/features/resources/ResourceDetailView.vue` `.resource-edit-modal .modal-body`.

## Takeaway

When a tall form modal scrolls an inner body element, reset that body's `scrollTop` as well as the panel's before verifying title or first-field geometry and visibility. Resetting only the outer scroll container can leave measured elements displaced or offscreen.

## History

- 2026-12-16 (FlightLog/Feature-T28, runs `Feature-T28-20261216-072655` and `Feature-T28-20261216-0911`, Implementor candidate verified by Evaluators): initial.
