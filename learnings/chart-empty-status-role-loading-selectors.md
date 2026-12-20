# Chart Empty State Status Role and Loading Selectors

A shared chart empty state that uses `role="status"` must not be used as the readiness marker for an enclosing asynchronous section.

## What Happened

In FlightLog Feature-T38 run `Feature-T38-20261220-1023`, Implementor pass 1 noted that [BatteryHealthChart.vue](../frontend/src/features/batteries/BatteryHealthChart.vue) renders its `.chart-empty` empty state with `role="status"`. The new complete-history section in [ResourceDetailView.vue](../frontend/src/features/resources/ResourceDetailView.vue) blocks on a dedicated `.battery-detail-health-loading` element while its charge pages load, and the browser helpers `waitForBatteryDetailHealthReady` and `readBatteryDetailHealth` in [browser-check.mjs](../frontend/tools/browser-check.mjs) target that dedicated element and `.state-error`. Waiting on any `[role="status"]` descendant would treat an empty chart as a finished load. Evaluator pass 1 verified the source and the handoff's declared absence of a retained failure; check-1 and check-2 browser runs passed.

## Takeaway

When a section loads asynchronous data and renders shared charts that can show empty states, give the loading indicator its own dedicated selector and class name, and target that selector in browser readiness checks and tests. Do not wait on a broad ARIA role such as `[role="status"]` that an empty chart or other status message can also match.

## History

- 2026-12-20 (FlightLog/Feature-T38, run `Feature-T38-20261220-1023`, Implementor pass 1 candidate verified by Evaluator pass 1): initial.
