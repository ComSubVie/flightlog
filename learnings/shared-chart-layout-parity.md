# Shared Chart Layout Parity

Keep compact detail styles off the shared chart grid and shared chart root when a detail view must match another detail view's chart layout, and verify parity with computed geometry at both wide and narrow breakpoints.

## What Happened

In FlightLog Bug-T30 run `Bug-T30-20261225-1612`, the model detail activity charts in `frontend/src/features/resources/ResourceStatisticsSection.vue` overrode the shared chart layout with `.detail-statistics-models .statistics-chart-grid { max-width: 560px; }` and `.detail-statistics-models :deep(.statistics-chart) { padding: 10px; gap: 6px; }`. The shared chart root in `frontend/src/features/statistics/StatisticsBarChart.vue` uses `padding: 14px` and `gap: 10px`, so the pilot detail charts were larger than the model detail charts. Implementor pass 1 removed only those two override rules and extended `verifyPilotModelStatisticsRole` in `frontend/tools/browser-check.mjs` with `readDetailChartGeometry`, `assertDetailPageOverflow`, `assertModelChartGeometryMatchesPilot`, and `settleDetailChartLayout`. The helpers compare the `Monthly flights` and `Monthly flight hours` figure widths within 1 CSS pixel and the computed `paddingLeft`, `paddingTop`, `rowGap`, and `columnGap` within 0.5 CSS pixels for the pilot and model detail pages at 1280x900 and 390x844, and assert no page-level horizontal overflow. The fresh check passed (`harness/runs/Bug-T30-20261225-1612/check-4/01-profile-1.log`, exit 0), and Evaluator pass 1 verified the diff, the assertions, and the preservation mapping in `harness/runs/Bug-T30-20261225-1612/evaluation-1.md`.

Because a container `max-width` cap only shrinks child figure width when the available width exceeds the cap, a parity comparison of figure width alone can pass at a narrow single-column breakpoint while a feature-level padding or gap override remains. The Evaluator pass 1 candidate about breakpoint coverage was checked against the removed rules, the shared `.statistics-chart` presentation, and the passing geometry assertions in the retained check log. jsdom does not perform CSS grid layout, so the real-browser geometry assertion is the durable regression.

## Takeaway

When a compact detail view must keep a shared chart layout, keep compact styles on the detail's summary cells, tables, and spacing, and do not override the shared chart grid width or the shared chart root padding and gap. Verify the parity in a real browser by comparing figure width and computed padding and gap values between the two detail kinds at both the desktop and mobile breakpoints, and assert page overflow there too. A `max-width` cap only shows in child figure width above the cap, so the narrow breakpoint needs the computed padding and gap comparison to catch overrides.

## History

- 2026-12-25 (FlightLog/Bug-T30, run Bug-T30-20261225-1612, Implementor pass 1 candidate verified by Evaluator pass 1, and Evaluator pass 1 breakpoint candidate verified by Orchestrator): initial.
