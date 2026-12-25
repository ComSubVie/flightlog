# Keep In-Range Chart Text Sizes Unchanged

When a chart typography ticket's required CSS pixel range already contains the current non-SVG text sizes, leave those sizes unchanged to avoid changing chart layout height.

## What Happened

In FlightLog Bug-T29 run `Bug-T29-20261225-1711`, the ticket required chart captions at 20–24 CSS pixels and legend, empty message, details summary, and data-table text at 10–13 CSS pixels. The shared chart components [StatisticsBarChart.vue](../frontend/src/features/statistics/StatisticsBarChart.vue) and [BatteryHealthChart.vue](../frontend/src/features/batteries/BatteryHealthChart.vue) already rendered 20 px captions, 11 px legend, empty message, and details text, and 10 px data-table text, all inside the required ranges, so Implementor pass 1 changed only the SVG tick and axis label font size and left the non-SVG sizes unchanged. Evaluator pass 1 verified the current sizes and the passing checks (`harness/runs/Bug-T29-20261225-1711/check-2/01-profile-1.log`, exit 0). A development-run observation that raising the in-range caption, legend, and summary sizes pushed an existing fixed mobile evidence fixture past its vertical fit check was not retained as run evidence and is not claimed here as an observation.

## Takeaway

When a typography requirement gives a range that already includes a chart's current text sizes, keep the in-range sizes and change only the values that fail the range. Increasing font sizes that already pass the range can change figure height and break existing fixed-geometry browser evidence assertions for no requirement benefit.

## History

- 2026-12-25 (FlightLog/Bug-T29, run `Bug-T29-20261225-1711`, Implementor pass 1 candidate verified as a source-level practice by Evaluator pass 1): initial.
