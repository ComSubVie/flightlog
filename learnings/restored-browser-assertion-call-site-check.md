# Check Call Sites When Restoring a Weakened Browser Assertion

When a revise pass restores a relaxed shared browser assertion, verify that every visible-state check calls the helper.

## What Happened

In FlightLog Feature-T47 run `Feature-T47-20261227-0107`, pass 1 relaxed the tooltip canvas-bounds check in `assertChartTooltipVisibleState` to skip canvases shorter than the tooltip. Evaluator pass 1 finding F1 required an unconditional assertion again. In pass 2, `assertChartTooltipRectInside(tooltip.rect, state.canvasRect, ...)` was restored inside `assertChartTooltipVisibleState` in [browser-check.mjs](../frontend/tools/browser-check.mjs), which every hover, replacement-hover, focus, and keyboard-step check for bar, scatter, box, and heatmap surfaces calls. Evaluator pass 2 checked the call sites and the fresh `check-12/01-profile-1.log` (exit 0) confirmed that the assertions ran at 1280x900 and 390x844.

## Takeaway

When a revision restores an assertion that an earlier pass weakened, confirm that the shared assertion helper is called from every visible-state path (hover, replacement hover, focus, and each keyboard step), not only defined. One call inside a common visible-state helper covers every surface and viewport that the scenarios exercise. Use a fresh real-browser check to confirm that the restored assertion actually runs.

## History

- 2026-12-27 (FlightLog/Feature-T47, run `Feature-T47-20261227-0107`, Evaluator pass 2 discovery verified by the same pass): initial.
