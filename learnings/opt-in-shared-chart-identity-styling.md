# Opt In to Shared Chart Identity Styling

A shared chart component that adds new per-series styling should keep it behind an opt-in prop so existing callers keep their prior rendering.

## What Happened

In FlightLog Feature-T39 run `Feature-T39-20261220-1630`, the all-battery health charts needed a stable per-battery color, marker shape, trendline dash, and box pattern, while the Feature-T38 battery detail charts had to render unchanged. Implementor pass 1 attached optional `batteryId` metadata to the shared series and box builders in [batteryHealth.ts](../frontend/src/features/batteries/batteryHealth.ts) and added a `useBatteryIdentity` prop to [BatteryHealthChart.vue](../frontend/src/features/batteries/BatteryHealthChart.vue) that defaults to `false`. [BatteryHealthView.vue](../frontend/src/features/batteries/BatteryHealthView.vue) enables it for the eight all-battery charts, and [batteryVisit.test.ts](../frontend/src/features/resources/batteryVisit.test.ts) asserts that the battery detail charts keep their existing figures, legends, marker glyphs, and data tables without inline identity styling. Evaluator pass 1 verified the source and the fresh `check-2` component and browser runs in `harness/runs/Feature-T39-20261220-1630/evaluation-1.md` and `harness/runs/Feature-T39-20261220-1630/check-2/08-profile-1.log`.

## Takeaway

When a change adds styling or new per-series metadata to a shared chart component or builder, gate the new rendering behind an opt-in prop or flag whose default keeps the old behavior, and assert the existing caller's unchanged render in its own test. Optional metadata fields on shared builders are safe when default rendering ignores them. This preserves callers that a ticket says must stay unchanged without duplicating the chart component.

## History

- 2026-12-20 (FlightLog/Feature-T39, run `Feature-T39-20261220-1630`, Implementor pass 1 candidate verified by Evaluator pass 1): initial.
