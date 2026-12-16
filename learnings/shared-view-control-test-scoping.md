# Shared-View Control Test Scoping

Moving existing controls into a shared page can make old page-wide test selectors match unrelated controls; scope preserved assertions to the owning section.

## What Happened

In FlightLog Feature-T29 run `Feature-T29-20261216-113802`, the flight export and import controls moved from `/flights` to `/data-transfer` beside the administrator backup download and import controls. Existing backup component tests and browser checks used page-wide selectors such as `button.button-primary`, `input[type=file]`, and `.data-transfer-view [role=status]`; those selectors became ambiguous once the moved flight controls shared the page. Implementor pass 1 kept the unique flight control ids and section classes and scoped the preserved backup assertions to `.backup-warning`, `.backup-import`, `.backup-import .preview-result`, and `.backup-status`. Evaluator pass 1 verified the component tests and browser scenarios in `harness/runs/Feature-T29-20261216-113802/evaluation-1.md` and fresh `harness/runs/Feature-T29-20261216-113802/check-3/`.

## Takeaway

When controls move into a view that already contains generic buttons, inputs, alerts, or status regions, update the preserved test and browser selectors to the owning section or a unique control id. Do not rely on page-wide first-match selectors. This is a test-selector rule, not a CSS scoping rule; see `learnings/scope-shared-css-selectors-to-ticket-controls.md` for shared stylesheet scoping.

## History

- 2026-12-16 (FlightLog/Feature-T29, run `Feature-T29-20261216-113802`, Implementor candidate verified by Evaluator pass 1): initial.
