# Async View Visit Generations

Resource identity alone cannot reject obsolete responses after navigation away from and back to the same record.

## What Happened

In FlightLog Feature-T7, run `Feature-T7-20261116-0915`, the first Evaluator reproduced an old flight response overwriting a newer visit after A-to-B-to-A navigation. The Implementor corrected [ResourceDetailView.vue](../../frontend/src/features/resources/ResourceDetailView.vue) to capture a load generation and guard subordinate results, errors and completion paths as well as record identity. Durable public-component regressions in [flightCorrection.test.ts](../../frontend/src/features/resources/flightCorrection.test.ts) cover old detail, prerequisite, audit and post-save work. The final Evaluator independently proved that the rendered-loading test fails when a stale completion unconditionally clears the current loading state. All criteria were accepted in [evaluation 3](../../harness/archive/runs/Feature-T7-20261116-0915/evaluation-3.md).

In FlightLog Dev-T13, the Implementor cleared already-rendered charge rows and page totals when a battery visit changes; the continuation Evaluator verified [batteryVisit.test.ts](../../frontend/src/features/resources/batteryVisit.test.ts) with a distinctive B row while the new A charge page is pending.

## Takeaway

Bind asynchronous view work to a visit or operation generation as well as the selected resource. Apply the guard before every result, error and completion mutation, including subordinate reads. Prove away-and-back navigation and a stale completion while the current visit is still loading; checking only final detail text can miss a prematurely cleared loading indicator.

When the current detail is displayed before subordinate reads complete, also clear prior subordinate rows and totals, then test the pending state using distinguishable data from the previous selection.

## History

- 2026-11-16 (FlightLog/Feature-T7, run `Feature-T7-20261116-0915`, discovered by Evaluator 1, corrected by Implementor pass 2, independently verified through Evaluator 3): initial.
- 2026-12-01 (FlightLog/Dev-T13, run `Dev-T13-20261201-2117`, Implementor discovery and continuation Evaluator verification): added pending subordinate-data guidance.
