# Shared-View Control Test Scoping

Moving existing controls into a shared page can make old page-wide test selectors match unrelated controls; scope preserved assertions to the owning section.

## What Happened

In FlightLog Feature-T29 run `Feature-T29-20261216-113802`, the flight export and import controls moved from `/flights` to `/data-transfer` beside the administrator backup download and import controls. Existing backup component tests and browser checks used page-wide selectors such as `button.button-primary`, `input[type=file]`, and `.data-transfer-view [role=status]`; those selectors became ambiguous once the moved flight controls shared the page. Implementor pass 1 kept the unique flight control ids and section classes and scoped the preserved backup assertions to `.backup-warning`, `.backup-import`, `.backup-import .preview-result`, and `.backup-status`. Evaluator pass 1 verified the component tests and browser scenarios in `harness/runs/Feature-T29-20261216-113802/evaluation-1.md` and fresh `harness/runs/Feature-T29-20261216-113802/check-3/`.

## Takeaway

When controls move into a view that already contains generic buttons, inputs, alerts, or status regions, update the preserved test and browser selectors to the owning section or a unique control id. Do not rely on page-wide first-match selectors. When a new input joins a shared filter row, narrow existing browser-check count or form selectors to the intended control type or selector (for example `.filter-row input.filter-input[type="date"]`) and assert the new control separately. This is a test-selector rule, not a CSS scoping rule; see `learnings/scope-shared-css-selectors-to-ticket-controls.md` for shared stylesheet scoping.

## History

- 2026-12-16 (FlightLog/Feature-T29, run `Feature-T29-20261216-113802`, Implementor candidate verified by Evaluator pass 1): initial.
- 2026-12-30 (FlightLog/Feature-T57, run `Feature-T57-20261230-1430`, Implementor pass 1 candidate verified by continuation Evaluator pass 1): added the shared filter-row count-selector narrowing case; adding `#flight-search-input` to the shared `.filter-row` broke the existing `consistent select controls` browser scenario, which counted `.filter-row input.filter-input` (`harness/runs/Feature-T57-20261230-1430/check-1/04-profile-3.log`, exit 1, `The Flights filter row did not finish loading its select options.`); narrowing the count to `.filter-row input.filter-input[type="date"]` and asserting the new search input separately passed in `harness/runs/Feature-T57-20261230-1430/check-3/04-profile-3.log` (exit 0); source [browser-check.mjs](../frontend/tools/browser-check.mjs).
