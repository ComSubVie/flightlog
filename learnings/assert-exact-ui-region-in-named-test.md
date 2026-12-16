# Assert Exact UI Regions in the Named Test File

A required preservation assertion must inspect the exact UI region in the test file named by the ticket, not accept matching text elsewhere on the page.

## What Happened

In FlightLog Feature-T28 run `Feature-T28-20261216-072655`, Evaluator pass 1 returned `revise` for three missing assertions. The flight subtitle test in `frontend/src/features/resources/resourceDetailLayout.test.ts` checked only duration while a date existed in a detail-grid cell elsewhere; `frontend/src/features/resources/flightCorrection.test.ts` lacked an assertion that focus moved into the modal on open; and the pending-save modal test omitted the `Close form` button. Implementor pass 1 in replacement run `Feature-T28-20261216-0911` corrected the assertions, and Evaluator pass 1 verified them in `harness/runs/Feature-T28-20261216-0911/evaluation-1.md`.

## Takeaway

For preserved view details, assert the exact selector or UI region in the named test file; a whole-page text match or a sibling test can pass when the required region regresses. Cover every named dismiss action and focus transition explicitly.

## History

- 2026-12-16 (FlightLog/Feature-T28, runs `Feature-T28-20261216-072655` and `Feature-T28-20261216-0911`, Evaluator candidate verified in replacement evaluation): initial.
