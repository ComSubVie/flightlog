# CSS Subgrid Rows Align a Filter-Form Action Button with Input Boxes

A filter grid whose fields use `grid-template-rows: subgrid` lets a label-less action button share the input-box row instead of the label row.

## What Happened

In FlightLog Bug-T20 (run `Bug-T20-20261220-1728`, Implementor candidate verified by Evaluator pass 1 in `harness/runs/Bug-T20-20261220-1728/evaluation-1.md`), the `Reset filters` button in [BatteryHealthView.vue:378](../frontend/src/features/batteries/BatteryHealthView.vue) sat against the top of the filter row because `.battery-health-filters` aligned items at the start. Each `.filter-field` and `.filter-actions` column now spans three shared subgrid rows for the label, control, and error rows, and `.filter-actions .button` sits in row 2. The `verifyBatteryHealthResetAlignment` helper in [browser-check.mjs:11910](../frontend/tools/browser-check.mjs) passed in the `battery-health-admin`, `battery-health-pilot`, and `battery-health-viewer` scenarios in check attempts 1 and 3 (`harness/runs/Bug-T20-20261220-1728/check-1/07-profile-1.log`, `harness/runs/Bug-T20-20261220-1728/check-3/07-profile-1.log`), including the state with `#battery-health-min-capacity-error` visible, with top and bottom edges within 0.5 CSS pixels of the input and select boxes.

## Takeaway

When a filter grid gives each field a label above its control, use subgrid rows shared by all field and action columns and place a label-less action button in the control row. Do not use fixed padding or top offsets to imitate the label height: wrapping labels or a per-field validation message can change the row heights, and a shared subgrid row keeps the button aligned with the input boxes. Keep the subgrid rules scoped to the ticket's form so shared `.filter-input`, `.filter-select`, `.button`, and `.field-label` styles stay unchanged.

## History

- 2026-12-20 (FlightLog/Bug-T20, run `Bug-T20-20261220-1728`, Implementor candidate verified by Evaluator pass 1): initial.
