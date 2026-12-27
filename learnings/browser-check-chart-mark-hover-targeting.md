# Real-Browser Hover Targets for Chart Marks

A real-browser hover check on chart marks must choose a target that actually receives pointer input at the test point.

## What Happened

In FlightLog Feature-T47 run `Feature-T47-20261227-0107`, two chart mark shapes made index-based hover targets unreliable in [browser-check.mjs](../frontend/tools/browser-check.mjs). Identical x/y scatter points render at the same coordinates and the later DOM mark receives the pointer event, so a helper that hovered a mark by index showed the wrong series heading (`Health Chart NoRes ...` instead of `Health Chart Beta ...`) in `harness/runs/Feature-T47-20261227-0107/check-7/02-profile-1.log`; the helper now picks a candidate whose shape center passes `document.elementFromPoint` ownership. A box plot with equal minimum, median, and maximum renders a `.chart-box` rectangle with zero height, so the box mark could not be shown as a visible hover target in `check-5/02-profile-1.log` and `check-6/02-profile-1.log`; the helper falls back to the `.chart-box-median` line center with `allowZeroHeight`. Both fixes passed `check-8/02-profile-1.log` and the Evaluator's fresh `check-12/01-profile-1.log` (exit 0). Evaluator pass 1 verified the observations and fixes.

## Takeaway

When a real-CDP mouse check hovers a chart mark, confirm that `document.elementFromPoint` at the chosen test point returns that mark before dispatching the pointer move. For overlapping scatter points, select a mark whose center is the top hit. For a degenerate box plot with a zero-height box, hover the median line as the same whole-box mark and accept a zero-height target only for that fallback. Do not assume that a mark chosen by index is the mark the pointer reaches.

## History

- 2026-12-27 (FlightLog/Feature-T47, run `Feature-T47-20261227-0107`, Implementor pass 1 candidates verified by Evaluator pass 1, passing checks re-verified by Evaluator pass 2): initial.
