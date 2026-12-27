# Feature-T47. Add mouseover information to all charts

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "frontend/SPEC.md",
    "frontend/src/components/ChartTooltip.vue",
    "frontend/src/components/chartTooltip.ts",
    "frontend/src/features/batteries/BatteryHealthChart.test.ts",
    "frontend/src/features/batteries/BatteryHealthChart.vue",
    "frontend/src/features/batteries/BatteryHealthView.test.ts",
    "frontend/src/features/batteries/batteryHealth.test.ts",
    "frontend/src/features/dashboard/DashboardView.test.ts",
    "frontend/src/features/resources/ResourceStatisticsSection.test.ts",
    "frontend/src/features/resources/batteryVisit.test.ts",
    "frontend/src/features/statistics/FlightTimeline.test.ts",
    "frontend/src/features/statistics/FlightTimeline.vue",
    "frontend/src/features/statistics/StatisticsBarChart.vue",
    "frontend/src/features/statistics/StatisticsView.test.ts",
    "frontend/src/features/statistics/flightStatistics.test.ts",
    "frontend/tools/browser-check.mjs"
  ],
  "checks": [
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "browser-check"]
    }
  ]
}
```

## Intent

Charts currently show values only in their marks, legends, and collapsed data tables. Users cannot inspect the value of a bar, calendar heatmap day, scatter point, or box plot with the mouse or keyboard. Every chart needs a clear hover and keyboard focus tooltip that shows the same values and formatting as its data table. The chart contract, data, colors, per-battery identity styling, accessibility, and tests must stay unchanged.

### Source

Source: owner request: "Since there are now quite some graphs I'd like some \"mouseover\" information for those. It might be an option to use Recharts for this - what do you think? They seem to work with vue (https://awesome.cube.dev/tools/recharts/vue)"; owner chat decisions: do not adopt Recharts or any new chart library because Recharts is React-only and a Vue wrapper would add React and ReactDOM to a Vue app and replace tested custom SVG geometry and accessibility; use a shared in-repo tooltip layer over the existing SVG marks for all chart surfaces and mark types; show the same tooltip on mouse hover and keyboard focus with a visible focus indicator; hide it on Escape, blur, or pointer leave; give focusable marks an accessible label; keep the calendar heatmap to one tab stop with arrow-key day inspection or an equivalent bounded keyboard design; keep the tooltip inside the chart area and non-interactive; avoid duplicate native browser title tooltips; keep data-table formatting and every existing chart contract; no backend, API, OpenAPI, dependency, or role/permission changes; baseline revision `0eadb6426ecef03f0bcc0387e2613a0c70d791b3`.

## Scope and contract

- Do not add Recharts, React, ReactDOM, or any dependency. Keep the existing custom SVG charts. Add one shared tooltip layer in `frontend/src/components/ChartTooltip.vue` and `frontend/src/components/chartTooltip.ts`, and use it from the three shared chart components `frontend/src/features/statistics/StatisticsBarChart.vue`, `frontend/src/features/statistics/FlightTimeline.vue`, and `frontend/src/features/batteries/BatteryHealthChart.vue`. This covers every chart surface: Dashboard, Statistics, pilot and model resource statistics, all-battery Health tabs, and battery detail charts. Do not change the page views, backend code, API behavior, OpenAPI contracts, generated types, dependencies, roles, permissions, or guide capture definitions.
- Show tooltips for every mark type: vertical bars, calendar heatmap cells, scatter points, and box plots. A bar is one plotted bar; a heatmap mark is one day cell; a scatter mark is one point in its series; a box-plot mark is the complete box plot for one series, including box, whiskers, caps, and median, so hovering or focusing any part of that box plot shows the same tooltip. Trendlines and overall trendlines are not marks and need no tooltip.
- Tooltip content must show the mark's values with the same labels and formatting as the matching data table row and cells. For a bar, include the bar's row label, its series or legend name where present, and its plotted value formatted exactly like the matching table value cell. For a heatmap cell, include the UTC date label and the flights count formatted like the `Date` and `Flights` table cells. For a scatter point, include the series name, the x value formatted like the table x cell, and the y value formatted like the table y cell, including integer rounding where the chart uses it. For a box plot, include the series name and the `Minimum`, `Q1`, `Median`, `Q3`, and `Maximum` values formatted like the matching table cells, including integer rounding for `Maximum` where the chart uses it. Use the same formatter and UTC label functions as the data table; never reformat values only for the tooltip.
- Pointer hover over a mark opens its tooltip, and pointer leave hides it. Moving from one mark to another replaces the tooltip. Keyboard focus on a focusable mark opens the same tooltip as hover and shows a visible focus indicator on the mark; blur hides the tooltip. Escape hides the currently visible tooltip, including a tooltip opened by pointer hover without focus, keeps focus where it is, and leaves the tooltip hidden until the mark is hovered or focused again. When a mark is both hovered and focused, the tooltip stays visible until the first of blur, pointer leave, or Escape hides it. There is no explicit toggle and no persistent open state. Only one tooltip is visible at a time.
- Each bar, scatter point, and box-plot mark is keyboard focusable in the normal Tab order and exposes an accessible label carrying the same information as its tooltip: the same mark label, series name where applicable, and formatted values. The visual focus indicator must be visible and distinguishable from the unfocused mark while the tooltip is shown. Escape must keep focus on the mark.
- Keep the calendar heatmap from creating hundreds of tab stops. The heatmap grid has exactly one tab stop, and its days are not individually focusable. When the grid tab stop has focus, it inspects one day and shows that day's tooltip: the initial inspected day is the first day with a cell; Left and Right move to the previous or next day in the grid; Up and Down move seven days previous or next when that day exists in the grid; each inspected day updates the tooltip and the grid's accessible label with the same day information. The collapsed data table stays the accessible fallback, and an empty heatmap has no tab stop or tooltip.
- Render the shared tooltip as a non-SVG HTML overlay in the chart canvas, outside the SVG, so it does not scale with the SVG viewBox or alter SVG geometry, role, title, or description. Its rendered rectangle must stay inside the chart canvas bounds and must not be clipped by the chart figure at 390x844 or 1280x900. Set `pointer-events: none`; the tooltip must not contain focusable controls or capture pointer input. Use an existing application surface and text color pair, such as `#f4f4ee` text on `#24352d`, with tooltip text contrast of at least 4.5:1 against its rendered background and text in the existing chart small-text scale at 11 CSS pixels. Do not add new chart colors or change chart backgrounds, legend markers, identity colors, or other application typography.
- Keep every existing chart contract: `figure[data-chart-title]`, accessible caption linked by `aria-labelledby`, SVG `role="img"` with root `<title>` and nonblank `<desc>`, visible legend with its label and items, collapsed `Show data table for <title>` details with accessible table, caption, headers, rows, and plotted values, the empty message `No values are available for this chart.` with `role="status"` and no marks, finite coordinates with no `NaN` or `Infinity`, existing geometry builders and chart metric rules, existing chart data, and all existing chart titles, legends, labels, and tables. Empty charts have no tooltip and no focusable marks.
- Keep battery identity styling unchanged. `BatteryHealthChart.vue` keeps `useBatteryIdentity` opt-in with its `false` default, battery detail charts keep their existing render, marker shapes, glyphs, legends, and data tables without inline identity styles, and all-battery charts keep the same stable battery colors, marker shapes, trendline dashes, and box patterns in charts and legends.
- Remove the per-cell native SVG `<title>` elements from heatmap cells in `FlightTimeline.vue` because the custom tooltip replaces them. Keep the chart root SVG `<title>` and `<desc>`. Do not add native `<title>` elements to bars, scatter points, or boxes that show the custom tooltip.
- Existing chart tests in `frontend/src/features/statistics/FlightTimeline.test.ts`, `frontend/src/features/statistics/StatisticsView.test.ts`, `frontend/src/features/batteries/BatteryHealthView.test.ts`, `frontend/src/features/batteries/batteryHealth.test.ts`, `frontend/src/features/resources/ResourceStatisticsSection.test.ts`, `frontend/src/features/resources/batteryVisit.test.ts`, `frontend/src/features/dashboard/DashboardView.test.ts`, and `frontend/src/features/statistics/flightStatistics.test.ts` must keep passing. Update existing assertions only where the new tooltip behavior or removed per-cell native titles require it, and keep all chart contract, identity, geometry, and empty-state coverage.
- Update `frontend/SPEC.md` chart descriptions to document the shared tooltip behavior, what each mark tooltip shows, hover and keyboard focus behavior, Escape, blur, and pointer leave end states, accessible focus labels, the visible focus indicator, the heatmap single tab stop with arrow-key day inspection, non-interactive tooltip placement inside the chart area, removal of duplicate native mark titles, tooltip text contrast, and the preserved chart and identity contracts. Remove or correct any contradictory chart statement in `frontend/SPEC.md`. Do not change metric, API, or unrelated product rules.
- Prerequisites: None.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T47.md`
- `harness/tickets/done/Feature-T47.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`

The frontend source and test paths are covered by the built-in `frontend/src/` allowance, including the new files under `frontend/src/components/` and `frontend/src/features/batteries/`. The listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `chart-tooltip-component-heatmap-bars` in `frontend/src/features/statistics/FlightTimeline.test.ts`: assert that the heatmap figure has exactly one keyboard tab stop for the grid and no per-day tab stops, that the initial focus inspects the first day and shows its tooltip and accessible label with the same UTC date and plain-integer flights formatting as the table row, that Left and Right move by one day, Up and Down move by seven days when a day exists, that the tooltip and accessible label update with each inspected day, and that empty heatmap data has no tab stop or tooltip. Assert that both monthly bar charts show a tooltip on hover and focus with the row label, legend name, and plotted value formatted exactly like the matching table cell, that the focusable bar has an accessible label carrying the same information, and that Escape, blur, and pointer leave hide the tooltip while Escape keeps focus. Assert that no heatmap cell, bar, scatter point, or box mark contains a native `<title>` element and that the chart root `<title>` and `<desc>` remain. Assert the tooltip is hidden by default, has `pointer-events: none`, has no focusable controls, stays inside the chart canvas, and that existing chart contracts, legends, data tables, geometry, and empty states still pass.
- `chart-tooltip-component-battery` in the new `frontend/src/features/batteries/BatteryHealthChart.test.ts`: assert tooltip behavior for every scatter point shape and for box plots. Hover and focus show the tooltip with the series name and formatted x and y values copied from the matching scatter table row, and with the series name and formatted `Minimum`, `Q1`, `Median`, `Q3`, and `Maximum` values copied from the matching box table row, including integer rounding where configured. Assert the focusable point or box mark carries an accessible label with the same information, the box-plot whole mark is the hover and focus target, focus shows a visible focus indicator, blur, pointer leave, and Escape hide the tooltip, hover-only Escape hides it, and hover plus focus stays visible until the first hide event. Assert `useBatteryIdentity` default rendering adds no inline identity styles to points, markers, boxes, or trendlines; assert all-battery identity styling and battery detail default rendering are unchanged; assert empty charts have no focusable marks or tooltip; assert existing chart contracts remain.
- `chart-tooltip-component-statistics` in `frontend/src/features/statistics/StatisticsView.test.ts`: assert all seven Statistics charts expose the tooltip behavior for their mark types, including duration distribution, weekday, hour, and month bar charts whose displayed values are formatted like their table cells and heatmap day inspection, and that the shared figure, legend, table, and empty-state contracts still pass. Keep the existing chart contract assertions and update only assertions that covered removed native per-cell titles or new focusable mark metadata.
- `chart-tooltip-browser` in `frontend/tools/browser-check.mjs`: keep all existing scenario names and guide capture definitions unchanged. Extend the named ADMIN scenarios `statistics-admin`, `statistics-dashboard`, `pilot-model-statistics-admin`, and `battery-health-admin` with a shared helper that uses real Chrome DevTools Protocol mouse input for hover and real CDP keyboard input (`pressBrowserKey` or `Input.dispatchKeyEvent`) for focus and key actions; do not use synthetic DOM events or element `.click()` for keyboard or focus requirements. In these scenarios: assert hover over a bar, heatmap cell, scatter point, and box plot shows the expected tooltip with labels and values matching the corresponding data table cell formatting; assert tooltip `pointer-events` is `none`, its rendered rectangle stays inside the chart canvas at 390x844 and 1280x900, no page-level horizontal overflow appears, only one tooltip is visible, tooltip text contrast against its rendered background is at least 4.5:1, and no mark has a native `<title>` tooltip; assert real keyboard focus on a focusable mark shows the same tooltip and a visible focus indicator, that observed `document.activeElement` is the expected mark or heatmap grid before and after each key action, that Tab reaches focusable marks in normal order, that Escape, blur, and pointer leave hide the tooltip as specified, and that the heatmap grid has exactly one tab stop with ArrowLeft, ArrowRight, ArrowUp, and ArrowDown changing the inspected day tooltip and accessible label while focus stays on the grid. Assert the 8 all-battery tabs each expose scatter and box tooltips with the preserved battery identity styling, the battery detail charts expose scatter tooltips without inline identity styles, the dashboard timeline charts expose heatmap and bar tooltips, the Statistics page exposes all seven chart tooltips, and pilot and model detail statistics charts expose their tooltips. Keep existing chart helper assertions passing; update a helper only where it must read through the new non-interactive tooltip overlay or focusable mark metadata while keeping the existing chart contract checks.
- `chart-tooltip-documentation-review`: update `frontend/SPEC.md` as described in Scope and contract, then search `frontend/SPEC.md` for `read-only inline SVG figure`, `chart`, `tooltip`, and `native` and confirm no contradictory chart statement remains. If another tracked specification outside the execution profile contains a stale chart statement, record it as follow-up work instead of editing it. Record the exact search command and result in the handoff.
- Retain these exact screenshot files under the active run folder's `evidence/` directory (replace `<run-id>` with that folder's actual ID; readers resolve the same run-folder basename under `harness/archive/runs/` when the active path is absent) and cite each literal full path in the handoff; screenshots remain run evidence, not implementation-commit paths. Capture them with `captureTicketEvidence(cdp, evidenceDir, ...)` while `FLIGHTLOG_BROWSER_EVIDENCE_DIR` points to that `evidence/` directory: `harness/runs/<run-id>/evidence/chart-tooltip-statistics-1280x900.png` — ADMIN `/statistics` at 1280x900 with a visible tooltip over a `Monthly flights` bar showing the month and flight count inside the chart area; `harness/runs/<run-id>/evidence/chart-tooltip-heatmap-keyboard-1280x900.png` — ADMIN `/statistics` at 1280x900 with keyboard focus on the flight calendar heatmap grid, a visible day tooltip, and the visible focus indicator; `harness/runs/<run-id>/evidence/chart-tooltip-battery-health-box-1280x900.png` — ADMIN `/batteries` Health view at 1280x900 with the `Normalized resistance distribution` tab active and a visible box-plot tooltip showing the series name and five-number summary; `harness/runs/<run-id>/evidence/chart-tooltip-battery-detail-390x844.png` — ADMIN battery detail page at 390x844 with a visible scatter-point tooltip inside the chart area.

Standard project checks:

- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check` with `FLIGHTLOG_BROWSER_EVIDENCE_DIR` set to the active run folder's `evidence/` directory. The browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- Profile checks: the execution profile lists `npm run browser-check` because the runner adds the automatic frontend typecheck, test, and build checks. Confirm every changed path stays inside the execution profile paths. No backend, API annotation, OpenAPI generation, or frontend API type generation is required because no API contract changes. No harness, gate, role, or template changes are part of this ticket; no harness gate self-test is required.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`.

## One-time manual verification

None. The real-browser hover, keyboard, focus, tooltip geometry, contrast, and screenshot checks verify the visible behavior. If the browser check cannot run, report the exact command and failure; do not claim visual verification.

## Acceptance criteria

1. No chart library or dependency is added. A shared in-repo tooltip layer serves every chart on the Dashboard, Statistics, pilot and model resource statistics, all-battery Health tabs, and battery detail charts, and every bar, calendar heatmap day cell, scatter point, and box-plot series mark shows tooltip information.
2. Hover and keyboard focus show the same tooltip for a mark. Tooltip labels and values use the exact formatting of the matching data table row and cells, including UTC date labels and integer rounding where the chart uses it. Each focusable mark or heatmap grid exposes an accessible label carrying the same information, and focused marks show a visible focus indicator.
3. Pointer leave hides a hover tooltip, blur hides a focus tooltip, Escape hides the visible tooltip including one opened by hover without focus and keeps focus, and a mark that is both hovered and focused stays visible until the first hide event. Only one tooltip is visible at a time, and there is no persistent open state.
4. The calendar heatmap has exactly one tab stop, arrow-key day inspection updates the tooltip and accessible label, days are not individual tab stops, and the collapsed data table remains the accessible fallback.
5. The tooltip is a non-interactive HTML overlay inside the chart canvas, stays inside the chart area, has `pointer-events: none`, has tooltip text contrast of at least 4.5:1, and does not create page-level horizontal overflow at 390x844 or 1280x900.
6. Existing chart contracts, data, colors, geometry, legends, captions, tables, empty states, per-battery identity styling including `useBatteryIdentity` default behavior, accessibility, and tests remain unchanged, and no chart mark has a duplicate native `<title>` tooltip while chart root `<title>` and `<desc>` stay.
7. `frontend/SPEC.md` documents the tooltip and keyboard behavior with no contradictory statement, all standard frontend checks and `npm run browser-check` pass, the listed screenshot files exist and are cited in the handoff, and no backend, API, OpenAPI, generated type, dependency, or role/permission change is present.

## Optional: Specification changes

`frontend/SPEC.md` may change in the statistics chart descriptions, battery health chart descriptions, and shared chart interaction statements to document the tooltip, keyboard focus, heatmap inspection, tooltip placement, and contrast behavior described in Scope and contract. Do not change metric definitions, API rules, permissions, or unrelated product behavior. No other specification change is required.
