# Chart Canvas Minimum-Height Window

A CSS minimum height that fixes a degenerate chart canvas needs a lower bound from the tooltip height and an upper bound from the smallest normal canvas height.

## What Happened

In FlightLog Feature-T47 run `Feature-T47-20261227-0107`, the unfiltered dashboard calendar heatmap uses zero-filled daily buckets from 2026 to 2041 and rendered its `.chart-canvas` only 9.515625 CSS pixels high at 1280x900, while the shared tooltip is 46.78125 CSS pixels high. The rectangles are recorded in `harness/runs/Feature-T47-20261227-0107/check-1/02-profile-1.log`, and Evaluator pass 1 recorded the defect as finding F1 in `harness/runs/Feature-T47-20261227-0107/evaluation-1.md`. In pass 2, a 60px minimum height pushed the mobile `ADMIN: statistics-admin` evidence past its fully-visible wait and failed in `harness/runs/Feature-T47-20261227-0107/check-10/02-profile-1.log` (exit 1). A 52px minimum height in [FlightTimeline.vue](../frontend/src/features/statistics/FlightTimeline.vue) (`heatmapCanvasStyle`) contains the tooltip, stays below the 55.6 CSS pixel mobile heatmap canvas height, and passed `check-11/02-profile-1.log` and the Evaluator's fresh `check-12/01-profile-1.log` (exit 0). [FlightTimeline.test.ts](../frontend/src/features/statistics/FlightTimeline.test.ts) asserts the style minimum and covers `positionChartTooltip` in [chartTooltip.ts](../frontend/src/components/chartTooltip.ts) with a canvas shorter than the tooltip and with a heatmap-sized canvas. Evaluator pass 2 verified the two-bound rule and the component and browser coverage.

## Takeaway

When a chart canvas can collapse below the shared tooltip height, give the canvas a CSS minimum height in the window between the lower bound (the tallest rendered tooltip for that chart) and the upper bound (the smallest normal rendered canvas height across the tested breakpoints). A value below the upper bound only expands the degenerate canvas. A value above it shifts normal layouts and can break existing fully-visible mobile evidence waits. Keep the SVG geometry and the required tooltip text size unchanged, and cover both sides with a component assertion on the minimum, a short-canvas placement case, and a real-browser check at both viewports.

## History

- 2026-12-27 (FlightLog/Feature-T47, run `Feature-T47-20261227-0107`, pass-1 Implementor and Evaluator candidates extended by pass-2 Evaluator discovery, verified by Evaluator pass 2): initial.
