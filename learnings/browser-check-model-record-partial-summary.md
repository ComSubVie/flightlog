# Browser Check Model Record Events Are Partial Projections

A browser-check `modelRecord` API event summary carries only a fixed subset of model fields, so assertions on omitted metadata must use the rendered DOM or extend the projection explicitly.

## What Happened

In FlightLog Feature-T43 run `Feature-T43-20261223-1609`, the Implementor's check attempt 1 asserted `wingspanMm` and `manufacturer` on `event.modelRecord` and failed because the summary built in `frontend/tools/browser-check.mjs:2815-2822` records only `id`, `name`, `buildDate`, `status`, `pilotIds`, and `batteryCompatibility`. The retained failure is `harness/runs/Feature-T43-20261223-1609/check-1/02-profile-1.log` (exit 1), and the Evaluator verified the source range in `harness/runs/Feature-T43-20261223-1609/evaluation-1.md`.

## Takeaway

Assert model metadata omitted from `event.modelRecord` through the rendered DOM, for example the `.model-header-meta` badges, or extend the summary explicitly. Do not assume `event.modelRecord` is the complete `ModelResponse`.

## History

- 2026-12-23 (FlightLog/Feature-T43, run `Feature-T43-20261223-1609`, Implementor candidate verified by Evaluator): initial.
