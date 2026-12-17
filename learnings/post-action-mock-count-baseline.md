# Post-Action Mock Count Assertions Need a Baseline

A post-action assertion that a mock call count is greater than zero can pass because of an initial mount call and does not prove the action triggered a refresh.

## What Happened

In FlightLog Feature-T30 run `Feature-T30-20261217-1643`, Evaluator pass 1 finding R1 found that `frontend/src/features/users/UserManagementView.test.ts` asserted `expect(mocks.pilotImage.mock.calls.length).toBeGreaterThan(0)` after a manager assignment refresh. The initial mount already called `pilotImage`, so the assertion could not fail if the refresh reload was removed. Pass 2 records `imageCallsBeforeAssignment` after mount and asserts the count increases after the refresh; `UserManagementView.vue` increments `pilotImageVersion` and `ModelImage.vue` watches `[src, version]`. Evaluator pass 2 verified the corrected assertion.

## Takeaway

For refresh or reload assertions driven by mocks, record the call count or rendered state before the triggering action and assert the change after it. Reset mocks between tests so an earlier mount cannot satisfy a later action assertion.

## History

- 2026-12-17 (FlightLog/Feature-T30, run `Feature-T30-20261217-1643`, Evaluator pass 1 finding R1, Implementor pass 2, Evaluator pass 2 verification): initial.
