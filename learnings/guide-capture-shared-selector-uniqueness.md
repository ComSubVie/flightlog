# Guide Capture Selector Uniqueness With New Detail Sections

Stub a new detail-section API with the unavailable fixture in guide capture scenarios when the section reuses an existing guide capture selector.

## What Happened

In FlightLog Feature-T65 run `Feature-T65-20270102-1000`, the new airfield detail `Airfield conditions` section renders a `.detail-grid` value grid when conditions are available. The guide captures `ADMIN: shared airfield create and edit` and `VIEWER: capture the read-only real and fictional Austrian airfields` use `.detail-grid` as a capture target, so the shared stub `startAirfieldConditionsGuideStub` in [browser-check.mjs](../frontend/tools/browser-check.mjs:4777) defaults to `AIRFIELD_CONDITIONS_UNAVAILABLE_FIXTURE`; the guide scenario at line 27293 and the shared enable at line 28628 render the conditions section without a second `.detail-grid`, so the capture selector stays unique. The tile fixture listener also returns early for `/api/weather/airfield-conditions` requests (`frontend/tools/browser-check.mjs:4620`). The full browser check passed 98 scenarios in check attempt 4 and Evaluator check attempt 5 (`harness/runs/Feature-T65-20270102-1000/check-4/04-profile-3.log`, `harness/runs/Feature-T65-20270102-1000/check-5/03-profile-3.log`, both exit 0). Evaluator pass 1 verified the practice in `harness/runs/Feature-T65-20270102-1000/evaluation-1.md`.

## Takeaway

When a new detail section can render another element with a class that an existing guide capture uses as a selector, stub its API response with the unavailable fixture in the guide capture scenarios so the extra element is not rendered and the capture target stays unique. Keep the assertions that need the populated section in their own scenario.

## History

- 2027-01-02 (FlightLog/Feature-T65, run `Feature-T65-20270102-1000`, Implementor candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
