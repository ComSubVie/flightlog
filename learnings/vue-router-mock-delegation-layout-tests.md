# vue-router Mock Delegation for Layout Tests

A test file that mocks `vue-router` can still host real-memory-router layout tests by delegating the mocked composables to the app's injected router.

## What Happened

In FlightLog Feature-T45 continuation run `Feature-T45-20261224-2133` pass 4, the layout regression tests had to move from the unprofiled `frontend/src/features/statistics/StatisticsLayout.test.ts` into the profiled `frontend/src/features/statistics/StatisticsView.test.ts`, which mocks `vue-router`. The mock now returns `inject(actual.routeLocationKey, null) ?? mocks.route` and `inject(actual.routerKey, null) ?? mocks.router` (`StatisticsView.test.ts:26-35`), so standalone view tests keep their mocks while a mounted real memory router supplies the real route and router to the real keyed `AppLayout`. The moved tests (`StatisticsView.test.ts:906-968`) still fail against the reverted `AppLayout.vue` key (`harness/runs/Feature-T45-20261224-2133/evidence/cmd4-regression-pre-fix-layout-test.log`, exit 1) and pass at HEAD (`evaluator4-statistics-view-test.log`, 19/19, exit 0).

## Takeaway

When a regression needs the real router but the only profiled test file mocks `vue-router`, delegate the mocked `useRoute` and `useRouter` to `inject(routeLocationKey, null)` and `inject(routerKey, null)` with the mocked value as fallback instead of adding a new test file. After moving a test for profile parity, re-run the pre-fix regression proof at the moved location.

## History

- 2026-12-24 (FlightLog/Feature-T45, run `Feature-T45-20261224-2133`, Implementor pass 4 candidate and Evaluator pass 4 candidates verified, persisted by Orchestrator closeout): initial.
