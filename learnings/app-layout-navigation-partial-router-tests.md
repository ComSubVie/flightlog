# Named AppLayout Navigation Routes Break Partial-Router Tests

Adding a named route to the shared `AppLayout` navigation breaks tests that mount `AppLayout` with a partial local router missing that route, so they need a stub route for the new name and their file needs a place in the execution profile.

## What Happened

In FlightLog Feature-T56 stopped run `Feature-T56-20261230-1033`, the ticket required the new main-navigation link `{ name: 'calendar', label: 'Calendar', icon: CalendarDays }` in `frontend/src/layouts/AppLayout.vue`. `frontend/src/features/statistics/StatisticsView.test.ts` mounts `AppLayout` with a partial local router (`buildLayoutRouter`) that had no `calendar` route, so two tests failed with `No match for {"name":"calendar","params":{}}` (retained at `harness/runs/Feature-T56-20261230-1033/evidence/dev-frontend-test-failure.log`, exit 1). The test file was missing from `Execution profile.paths` and became one of the two `DECISION NEEDED` conflicts that paused the run. The owner chose option A, ticket refinement `56ad7da10fb51e5b1e491c676a20298b11d49477` added the path and required the change, and continuation pass 1 commit `e52847963e3eda1c35a7a41427b77d6af515cc2f` added `{ path: 'calendar', name: 'calendar', component: StubPage('calendar') }` to `buildLayoutRouter`; the frontend suite then passed (41 Vitest files / 724 tests, `harness/runs/Feature-T56-20261230-1147/evidence/frontend-test.log`, exit 0) and Evaluator pass 1 verified it in `harness/runs/Feature-T56-20261230-1147/evaluation-1.md`. The profile-path rule is in [tool-managed-profile-path-boundaries.md](tool-managed-profile-path-boundaries.md) and the mocked-router delegation practice in [vue-router-mock-delegation-layout-tests.md](vue-router-mock-delegation-layout-tests.md).

## Takeaway

Before adding a named route to the shared `AppLayout` main navigation, search the frontend tests for mounts of `AppLayout` that use a partial local router, add a stub route for the new route name there, and keep those tests' original assertions unchanged. Include each affected test file in the ticket's `Execution profile.paths` from the start so the check does not fail after implementation.

## History

- 2026-12-30 (FlightLog/Feature-T56, run `Feature-T56-20261230-1147` with linked stopped run `Feature-T56-20261230-1033`, Implementor candidate verified by Evaluator pass 1 in `evaluation-1.md`, Orchestrator persistence): initial.
