# Geospatial Browser Assertions

Map-coordinate browser checks need exact persistence comparisons and field-to-column binding even when guide prose describes approximate locations.

## What Happened

In FlightLog Dev-T8 run `Dev-T8-20261121-1426`, Evaluator 1 found that overwriting picker coordinates before saving broke the selection-to-persistence proof. Evaluator 2 found that row-wide numeric membership could accept swapped latitude and longitude. The revised `frontend/tools/browser-check.mjs` checks the same picker values through save and detail, while `frontend/tools/user-guide.node-test.mjs` tests labeled coordinate columns and rejects a swapped row. Evaluators verified that full floating-point picker values persist even when guide prose rounds them approximately.

## Takeaway

Compare selected, submitted and persisted coordinate fields exactly when testing persistence; use approximation only for explicitly approximate prose or source comparisons. For register assertions, bind each value to its labeled column and include a swapped-value negative case.

## History

- 2026-11-21 (FlightLog/Dev-T8, run `Dev-T8-20261121-1426`, Evaluators and Implementors): initial.
