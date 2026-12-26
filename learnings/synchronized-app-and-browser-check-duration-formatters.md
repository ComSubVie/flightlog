# Synchronized App and Browser-Check Duration Formatters

The app duration formatter and the browser-check duration mirror must change together for a duration-format change.

## What Happened

In FlightLog Feature-T50 run `Feature-T50-20261226-1938`, the Implementor changed `formatDuration` in `frontend/src/features/statistics/flightStatistics.ts:127` from whole minutes to an hour-aware format and unified `ResourceDetailView.vue` and `ResourceListView.vue` on it. `frontend/tools/browser-check.mjs` still has an independent `statisticsDuration` mirror at line 11476 because browser scenarios cannot import the app module, and `correctedDurationLabel` at line 31433 calls that mirror. The Implementor also updated the `const duration = (seconds) => statisticsDuration(seconds)` alias at line 12887 and the duration statements in `docs/SPEC.md` and `frontend/SPEC.md`. The fresh browser check passed in `harness/runs/Feature-T50-20261226-1938/check-2/01-profile-1.log` (exit 0), and Evaluator pass 1 verified the candidate in `harness/runs/Feature-T50-20261226-1938/evaluation-1.md`.

## Takeaway

When you change the duration format, update the shared formatter in `frontend/src/features/statistics/flightStatistics.ts`, its unit test in `frontend/src/features/statistics/flightStatistics.test.ts`, the independent mirror `statisticsDuration` and its callers in `frontend/tools/browser-check.mjs`, and the duration statements in `docs/SPEC.md` and `frontend/SPEC.md` in the same change. A green app unit test does not prove the browser-check expectations follow the new format.

## History

- 2026-12-26 (FlightLog/Feature-T50, run `Feature-T50-20261226-1938`, Implementor candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
