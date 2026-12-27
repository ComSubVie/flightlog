# Browser-Check Tab Traversal Bound

A Tab traversal loop over a figure's focusable marks needs a bound derived from the mark count, and a required traversal must not be skipped.

## What Happened

In FlightLog Feature-T47 run `Feature-T47-20261227-0107`, `verifyBarChartTooltipSurface` in [browser-check.mjs](../frontend/tools/browser-check.mjs) limited Tab traversal to a fixed 120 steps. The unfiltered dashboard `Monthly flights` chart renders about 187 month bars, so the loop never observed focus leaving the figure and failed with `ADMIN dashboard Monthly flights Tab traversal never left its chart marks` in `harness/runs/Feature-T47-20261227-0107/check-5/02-profile-1.log`. Pass 1 added a `skipTabTraversal` option and used it for the dashboard bar charts, which removed the required Tab, blur-hide, and no-focus-ring assertions from the named `statistics-dashboard` scenario. Evaluator pass 1 recorded this as finding F2 in `harness/runs/Feature-T47-20261227-0107/evaluation-1.md`. Pass 2 removed the option and set the bound to `models.length + 1` from the figure's focusable mark count. The dashboard bar traversal passed `check-11/02-profile-1.log` and the Evaluator's fresh `check-12/01-profile-1.log` (exit 0).

## Takeaway

Derive a Tab traversal bound from the figure's focusable mark count (for example mark count plus one) instead of a fixed step cap. When a fixed cap makes a required traversal fail on a large chart, raise or derive the bound; do not add an option that skips a required Tab, blur, or focus assertion for a named scenario.

## History

- 2026-12-27 (FlightLog/Feature-T47, run `Feature-T47-20261227-0107`, Evaluator pass 1 discovery, pass-2 Implementor fix verified by Evaluator pass 2): initial.
