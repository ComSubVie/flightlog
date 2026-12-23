# Browser Check Shared Setup Failure Cascades

An assertion failure inside a shared browser-check setup scenario aborts assignment of shared fixture identifiers and makes many later unrelated scenarios fail with misleading errors.

## What Happened

In FlightLog Feature-T43 run `Feature-T43-20261223-1609`, check attempt 1 reported its first failure in `PILOT: model create, edit, and status` at `harness/runs/Feature-T43-20261223-1609/check-1/02-profile-1.log` line 26 (exit 1), before `setup.guideModelId` was assigned near the end of that scenario. About two dozen later scenarios then failed with consequences such as `400 /api/models/NaN` and `The UI-created guide flight was not uniquely discoverable after fixture replacement`. The source order in `frontend/tools/browser-check.mjs` confirms that the shared setup state is assigned after the failing assertion. The Evaluator verified the retained log and source order in `harness/runs/Feature-T43-20261223-1609/evaluation-1.md`.

## Takeaway

Read the first failing scenario in a profile log before judging later failures. When a shared setup scenario aborts, treat later failures as consequences of the first failure, and assign shared fixture identifiers before assertions that can abort setup.

## History

- 2026-12-23 (FlightLog/Feature-T43, run `Feature-T43-20261223-1609`, Evaluator discovery verified by Orchestrator): initial.
