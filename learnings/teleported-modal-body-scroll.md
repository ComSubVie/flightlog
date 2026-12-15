# Teleported Tall-Form Modal Body Scroll

A tall form that reuses shared fixed modal classes needs a bounded flex panel and a min-height-zero scrolling body to stay usable at short viewports.

## What Happened

In FlightLog Feature-T27 run `Feature-T27-20261215-170910`, the Implementor moved the airfield edit form in `frontend/src/features/resources/ResourceDetailView.vue` into the shared modal presentation inside the existing body `Teleport` (modal element at lines 411-418) and added scoped rules `.airfield-edit-modal { display: flex; flex-direction: column; overflow: hidden; }` and `.airfield-edit-modal .modal-body { flex: 1 1 auto; min-height: 0; overflow-y: auto; }` (lines 1644-1645). The `ADMIN: shared airfield create and edit` real-browser scenario in `frontend/tools/browser-check.mjs` verified at 390x600 that the modal body scrolls inside the panel, no horizontal overflow appears, and Cancel and Save remain reachable. Evaluator pass 1 verified the source and retained browser evidence in `harness/runs/Feature-T27-20261215-170910/evaluation-1.md`.

## Takeaway

When a tall form reuses shared modal classes inside a viewport-covering fixed panel, cap the panel, make the body a min-height-zero flex child with its own overflow, and verify scrolling and action reachability at a short narrow viewport. Keep the modal outside page-entry transforms and do not change shared modal rules for unrelated dialogs.

## History

- 2026-12-15 (FlightLog/Feature-T27, run `Feature-T27-20261215-170910`, Implementor candidate verified by Evaluator pass 1): initial.
