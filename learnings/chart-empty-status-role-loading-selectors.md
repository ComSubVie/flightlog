# Chart Empty State Status Role and Loading Selectors

A shared chart empty state that uses `role="status"` must not be used as the readiness marker for an enclosing asynchronous section.

## What Happened

In FlightLog Feature-T38 run `Feature-T38-20261220-1023`, Implementor pass 1 noted that [BatteryHealthChart.vue](../frontend/src/features/batteries/BatteryHealthChart.vue) renders its `.chart-empty` empty state with `role="status"`. The new complete-history section in [ResourceDetailView.vue](../frontend/src/features/resources/ResourceDetailView.vue) blocks on a dedicated `.battery-detail-health-loading` element while its charge pages load, and the browser helpers `waitForBatteryDetailHealthReady` and `readBatteryDetailHealth` in [browser-check.mjs](../frontend/tools/browser-check.mjs) target that dedicated element and `.state-error`. Waiting on any `[role="status"]` descendant would treat an empty chart as a finished load. Evaluator pass 1 verified the source and the handoff's declared absence of a retained failure; check-1 and check-2 browser runs passed.

## Takeaway

When a section loads asynchronous data and renders shared charts that can show empty states, give the loading indicator its own dedicated selector and class name, and target that selector in browser readiness checks and tests. Do not wait on a broad ARIA role such as `[role="status"]` that an empty chart or other status message can also match; the same pitfall applies when waiting for a status element's absence, so target the dedicated loading or inline-state selector instead.

## History

- 2026-12-20 (FlightLog/Feature-T38, run `Feature-T38-20261220-1023`, Implementor pass 1 candidate verified by Evaluator pass 1): initial.
- 2026-12-30 (FlightLog/Feature-T57, run `Feature-T57-20261230-1430`, Implementor pass 1 candidate verified by continuation Evaluator pass 1): added the absence-wait case; [AirfieldMap.vue](../frontend/src/features/resources/AirfieldMap.vue) renders `<p class="map-state" role="status">` while the map is visible, so the new `register-search-admin` browser scenario failed when asserting the airfield search control was hidden by waiting for absence of `[role="status"]` inside `.airfield-overview` (`harness/runs/Feature-T57-20261230-1430/check-2/04-profile-3.log`, exit 1, `The airfield search control stayed visible in the Map view.`); waiting for absence of `.airfield-overview .inline-state` passed in `harness/runs/Feature-T57-20261230-1430/check-3/04-profile-3.log` (exit 0); sources [browser-check.mjs](../frontend/tools/browser-check.mjs) and [ResourceListView.vue](../frontend/src/features/resources/ResourceListView.vue).
