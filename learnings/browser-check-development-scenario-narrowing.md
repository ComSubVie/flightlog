# Browser-Check Development Scenario Narrowing

Put development-only scenario narrowing in the shared `scenario()` helper behind an empty-by-default environment variable, and leave the required full run and its scenario inventory unchanged.

## What Happened

In FlightLog Feature-T61 run `Feature-T61-20261230-2057`, [browser-check.mjs](../frontend/tools/browser-check.mjs) gained a development-only `FLIGHTLOG_BROWSER_ONLY_SCENARIOS` comma-separated filter inside the shared `scenario()` helper; skipped scenarios report `SKIPPED (development narrowing)`. The unmodified full `npm run browser-check` passed (`harness/runs/Feature-T61-20261230-2057/evidence/frontend-browser-check-final.log`, exit 0, 92 scenarios, including `ADMIN: flight-weather-suggestion-admin: PASS`), and the narrowed run with only `flight-weather-suggestion-admin` passed with 89 skipped scenarios (`harness/runs/Feature-T61-20261230-2057/evidence/frontend-browser-check-narrow-dev.log`, exit 0). The continuation Evaluator pass 1 verified the mechanism in `harness/runs/Feature-T61-20261230-2149/evaluation-1.md` and reran the full suite successfully under `harness/runs/Feature-T61-20261230-2149/evidence/evaluator-1/`.

## Takeaway

When a browser-check suite is too slow to rerun fully during development, put narrowing in the shared `scenario()` helper behind an empty-by-default environment variable rather than in individual scenarios. Keep the required full command and its scenario inventory unchanged when the variable is empty, and name any prerequisite scenarios in the variable value when the target scenario depends on shared scenario state. Do not use a narrowed run as acceptance evidence in place of the full run.

## History

- 2026-12-30 (FlightLog/Feature-T61, run `Feature-T61-20261230-2057` Implementor pass 1 candidate, continuation Evaluator pass 1 in run `Feature-T61-20261230-2149`, Orchestrator persistence): initial.
