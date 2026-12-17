# Assert Exact UI Regions in the Named Test File

A required preservation assertion must inspect the exact UI region in the test file named by the ticket, not accept matching text elsewhere on the page.

## What Happened

In FlightLog Feature-T28 run `Feature-T28-20261216-072655`, Evaluator pass 1 returned `revise` for three missing assertions. The flight subtitle test in `frontend/src/features/resources/resourceDetailLayout.test.ts` checked only duration while a date existed in a detail-grid cell elsewhere; `frontend/src/features/resources/flightCorrection.test.ts` lacked an assertion that focus moved into the modal on open; and the pending-save modal test omitted the `Close form` button. Implementor pass 1 in replacement run `Feature-T28-20261216-0911` corrected the assertions, and Evaluator pass 1 verified them in `harness/runs/Feature-T28-20261216-0911/evaluation-1.md`. In FlightLog Bug-T18, Evaluator pass 1 in `harness/runs/Bug-T18-20261216-174048/evaluation-1.md` found that the browser table comparison wrapped the row-header check in `if (actual.rowHeader)`, so a missing `tbody th[scope="row"]` skipped the comparison, and the component `tableRows` helper accepted `td` in place of the row header. Implementor pass 1 in replacement run `Bug-T18-20261217-0724` required one `th[scope="row"]` as the first cell of every collection row in the component and browser assertions, and Evaluator pass 1 verified the fix in the fresh component and browser runs.

## Takeaway

For preserved view details, assert the exact selector or UI region in the named test file; a whole-page text match or a sibling test can pass when the required region regresses. Cover every named dismiss action and focus transition explicitly. Do not guard a required structural assertion with a conditional presence check; require the exact selector and per-row count so missing structure fails directly.

## History

- 2026-12-16 (FlightLog/Feature-T28, runs `Feature-T28-20261216-072655` and `Feature-T28-20261216-0911`, Evaluator candidate verified in replacement evaluation): initial.
- 2026-12-17 (FlightLog/Bug-T18, runs `Bug-T18-20261216-174048` and `Bug-T18-20261217-0724`, Implementor candidate verified by Evaluator pass 1): added the conditional presence-check guard pitfall for required structural assertions.
