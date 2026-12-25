# Fixed Rendered SVG Label Size Inside a Scaled ViewBox

SVG text inside a `viewBox`-scaled chart must set its font size in user units from the rendered scale so the effective CSS pixel size stays constant at every container width.

## What Happened

In FlightLog Bug-T29 run `Bug-T29-20261225-1711`, the shared chart components [StatisticsBarChart.vue](../frontend/src/features/statistics/StatisticsBarChart.vue) and [BatteryHealthChart.vue](../frontend/src/features/batteries/BatteryHealthChart.vue) set `font-size: 9px` on `.chart-tick-label` and `.chart-axis-label` in SVG user units. Because the SVG scales its fixed `viewBox` to the container width, the rendered label size changed with the chart width: small in narrow grids and mobile, large in full-width panels. Implementor pass 1 added a `--chart-label-size` custom property on the SVG root, measured the SVG width with `ResizeObserver` (plus the initial `getBoundingClientRect().width` on mount), computed the uniform scale `svgWidth / viewBoxWidth`, and set the label font size to `12 / scale` user units so the screen CTM cancels the viewBox scale. The labels keep their existing `<text>` elements, classes, text, attributes, and positions. The durable browser regression in [browser-check.mjs](../frontend/tools/browser-check.mjs) reads each label's effective size as `parseFloat(getComputedStyle(element).fontSize) * Math.hypot(ctm.a, ctm.b)` from `getScreenCTM()` and asserts 10–13 CSS pixels with at most 0.5 CSS pixels variation across 390x844, 1280x900, and 1600x1000. Evaluator pass 1 verified the source, the measurement helper, and the passing check (`harness/runs/Bug-T29-20261225-1711/check-2/01-profile-1.log`, exit 0).

## Takeaway

When SVG text must render at a fixed CSS pixel size inside a `viewBox`-scaled SVG, do not set the font size as a fixed user-unit value. Measure the rendered SVG width against the viewBox width (for example with `ResizeObserver`), set the label font size in user units to the target CSS pixel size divided by that scale, and pass it to the labels through a CSS custom property so the label markup and classes stay unchanged. Verify the result in a real browser with the computed font size multiplied by the SVG screen CTM scale rather than reading the declared font size.

## History

- 2026-12-25 (FlightLog/Bug-T29, run `Bug-T29-20261225-1711`, Implementor pass 1 candidate verified by Evaluator pass 1): initial.
