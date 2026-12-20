# Author Display Rules Override the Hidden Attribute

An author CSS `display` rule on an element overrides the user-agent `[hidden] { display: none }` rule, so pairing the `hidden` attribute with a CSS display rule needs an explicit display toggle.

## What Happened

In FlightLog Feature-T39 run `Feature-T39-20261220-1630`, Evaluator pass 1 noted that the tabbed all-battery Health panels in [BatteryHealthView.vue](../frontend/src/features/batteries/BatteryHealthView.vue) use `:hidden="activeTab !== index"` and `v-show="activeTab === index"` together. The component's `.battery-health-tabpanel { display: block; }` author rule overrides the browser default hidden rule, so the `hidden` attribute alone does not hide the panel visually. [BatteryHealthView.test.ts](../frontend/src/features/batteries/BatteryHealthView.test.ts) asserts both the hidden state and that only the selected chart figure is visible and exposed. Evaluator pass 1 discovery in `harness/runs/Feature-T39-20261220-1630/evaluation-1.md`.

## Takeaway

When a component uses the `hidden` attribute for the accessibility tree and also has an author CSS `display` rule on the same element, also toggle display with `v-show`, an inline display binding, or an explicit `[hidden]` CSS rule. Test both the `hidden` property and the rendered visibility or computed display. This keeps the accessibility tree and the visible layout consistent.

## History

- 2026-12-20 (FlightLog/Feature-T39, run `Feature-T39-20261220-1630`, Evaluator pass 1 discovery): initial.
