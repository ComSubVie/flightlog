# Bug-T29. Align chart typography with the surrounding text

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "frontend/SPEC.md",
    "frontend/src/features/batteries/BatteryHealthChart.vue",
    "frontend/src/features/batteries/BatteryHealthView.test.ts",
    "frontend/src/features/resources/ResourceStatisticsSection.test.ts",
    "frontend/src/features/resources/batteryVisit.test.ts",
    "frontend/src/features/statistics/FlightTimeline.test.ts",
    "frontend/src/features/statistics/FlightTimeline.vue",
    "frontend/src/features/statistics/StatisticsBarChart.vue",
    "frontend/src/features/statistics/StatisticsView.test.ts",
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

The charts use text sizes that differ from the surrounding application text. The three chart components set a 20px Barlow Condensed caption, an 11px legend, an 11px empty message and details summary, and 10px data-table text. SVG tick and axis labels use `font-size: 9px` in SVG viewBox user units in `StatisticsBarChart.vue`, `BatteryHealthChart.vue`, and `FlightTimeline.vue`. Because the SVG scales to its container with a fixed viewBox width, a rendered label changes size with the chart width: it is very small in narrow grids and on mobile, and much larger in full-width panels such as the all-battery Health tabs. Surrounding application text is mostly 10–13px with 20–24px section headings. Every chart's rendered text must read at a size consistent with the surrounding UI at 390x844, 1280x900, and 1600x1000, and SVG labels must not scale with the chart width.

### Source

Source: owner report: "Also the charts seem to have very different font sizes than the surrounding text."; baseline revision `0eadb6426ecef03f0bcc0387e2613a0c70d791b3`.

## Scope and contract

- Fix the chart typography defect in the three shared chart components `frontend/src/features/statistics/StatisticsBarChart.vue`, `frontend/src/features/statistics/FlightTimeline.vue`, and `frontend/src/features/batteries/BatteryHealthChart.vue`. The fix applies to every chart surface that uses them: Dashboard, Statistics, pilot and model resource statistics, all-battery Health tabs, and battery detail charts.
- At 390x844, 1280x900, and 1600x1000, every visible chart's rendered text must read at the surrounding application text scale. Measure CSS pixel sizes produced by the browser: chart captions (`figcaption`) must render at 20–24 CSS pixels; legend text (excluding the aria-hidden marker glyph), the empty message, the details summary, and data-table caption, header, and body text must render at 10–13 CSS pixels; SVG tick and axis labels must render at a fixed effective size in 10–13 CSS pixels, where the effective SVG size is the computed font size multiplied by the uniform SVG screen CTM scale (or an equivalent rendered measurement). Every chart with SVG tick or axis labels must keep the same effective SVG label size within 0.5 CSS pixels across all three viewports and across narrow, grid, and full-width chart widths. The existing zero-flight empty chart message must also render in the 10–13 CSS pixel range at the measured viewports.
- SVG tick and axis labels must not scale with the viewBox or container width. Keep them as SVG text elements with their existing `.chart-tick-label` and `.chart-axis-label` classes, text, and label positions so the chart accessibility and existing selector-based tests stay valid. The SVG root role, title, description, figure caption, legend, collapsed data table, and chart data stay unchanged.
- Keep chart layout, data, colors, identity styling, legends, captions, tables, accessibility, tooltip behavior, and other application typography unchanged. Keep the chart types, figure structure, grid placement, plot geometry, existing geometry builders and metric rules, chart titles, legends, tables, colors, battery identity colors, marker shapes, trendline dashes, box patterns, `useBatteryIdentity` opt-in behavior, empty states, and finite geometry behavior. Do not restyle application headings, body text, buttons, forms, registers, or other pages. Do not remove or reword chart labels to make them fit.
- Feature-T47 is independent of this ticket. If the shared chart tooltip from Feature-T47 is present, keep its behavior, non-interactive HTML overlay, placement, contrast, and text styling unchanged, and do not measure or scale it as SVG chart text.
- Existing chart component tests in `frontend/src/features/statistics/FlightTimeline.test.ts`, `frontend/src/features/statistics/StatisticsView.test.ts`, `frontend/src/features/batteries/BatteryHealthView.test.ts`, `frontend/src/features/resources/ResourceStatisticsSection.test.ts`, and `frontend/src/features/resources/batteryVisit.test.ts` must keep passing. Update an assertion only if the chosen non-scaling implementation changes label markup, and keep all chart contract, geometry, legend, data-table, identity, and empty-state assertions. Battery detail charts must keep no inline identity styles.
- Update `frontend/SPEC.md` chart descriptions to state that chart captions, legends, tick and axis labels, empty messages, and data-table text use the surrounding UI text scale at the three measured viewports, and that SVG tick and axis labels keep a fixed rendered CSS pixel size independent of the chart width. Remove or correct any contradictory chart typography statement. Do not change metric definitions, API rules, permissions, or unrelated product behavior.
- No backend, API, OpenAPI, generated type, dependency, role, permission, or guide capture definition changes are required.
- Prerequisites: None.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T29.md`
- `harness/tickets/done/Bug-T29.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`

The frontend source and test paths are covered by the built-in `frontend/src/` allowance. The listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `chart-typography-browser` in `frontend/tools/browser-check.mjs`: add a reusable measurement helper and keep all existing scenario names and guide capture definitions unchanged. For each measured chart figure, read the rendered text sizes of the caption (`figcaption`), legend text (`.chart-legend-item span:not(.legend-marker)` and excluding aria-hidden marker glyphs), empty message (`.chart-empty`), details summary (`details > summary`), data-table caption, header, and body cells (`.chart-table caption`, `.chart-table thead th`, `.chart-table tbody th`, `.chart-table tbody td`), and SVG tick and axis labels (`.chart-tick-label`, `.chart-axis-label`). Read HTML text size from `getComputedStyle(element).fontSize` in CSS pixels. Read SVG label effective size by multiplying `parseFloat(getComputedStyle(element).fontSize)` by the uniform SVG screen CTM scale `Math.hypot(ctm.a, ctm.b)` from `element.getScreenCTM()` (or an equivalent rendered measurement), and fail with diagnostics when the CTM is null, zero, or non-finite. Read collapsed data-table computed styles without opening the details control. Require every measured element to exist with non-empty text; fail with the chart title, selector, text, viewport, computed font size, CTM scale, effective size, and figure or SVG width when a value is missing or outside the range.
- `chart-typography-browser` viewports and surfaces: at each of 390x844, 1280x900, and 1600x1000, set the viewport with `setBrowserViewport`, wait for the exact viewport size, the finished page-entry animation, and settled layout before measuring, then measure every chart on each surface in the existing ADMIN scenarios. In `statistics-admin` ADMIN measure all seven `/statistics` charts, and in the existing zero-flight chart state measure the empty message; in `statistics-dashboard` ADMIN measure the three Dashboard timeline charts; in `pilot-model-statistics-admin` ADMIN measure the three pilot detail charts and two model detail charts; in `battery-health-admin` ADMIN measure all eight all-battery Health charts by activating each of the eight tabs at each viewport, and measure the three battery detail charts. Restore the viewport, active tab, and scroll position after measurement so later assertions in each scenario still pass. Assert no page-level horizontal overflow at each measured viewport.
- `chart-typography-browser` assertions: assert every caption is 20–24 CSS pixels; assert every legend text, empty message, details summary, and data-table caption, header, and body text is 10–13 CSS pixels; assert every SVG tick and axis label effective size is 10–13 CSS pixels. For each chart with SVG labels, assert the effective label size varies by at most 0.5 CSS pixels across the three viewports, record the rendered SVG width at each viewport, and assert at least one chart on each measured surface has a rendered SVG width difference of at least 40 CSS pixels between 390x844 and 1600x1000 while its effective label size stays within 0.5 CSS pixels. Keep the existing chart contract, legend, data table, identity, keyboard, and overflow assertions passing; do not weaken them.
- `chart-typography-browser` existing checks: keep the existing `statistics-admin`, `statistics-pilot`, `statistics-viewer`, `statistics-dashboard`, `pilot-model-statistics-admin`, `pilot-model-statistics-viewer`, and battery health role scenarios passing, including `readStatisticsPage`, `readDetailStatistics`, `readBatteryHealthActiveChart`, `readBatteryDetailHealth`, and their chart contract checks. Assert the chart titles, legends, data tables, empty states, identity colors and patterns, and existing browser assertions stay unchanged.
- Existing component tests: `frontend/src/features/statistics/FlightTimeline.test.ts`, `frontend/src/features/statistics/StatisticsView.test.ts`, `frontend/src/features/batteries/BatteryHealthView.test.ts`, `frontend/src/features/resources/ResourceStatisticsSection.test.ts`, and `frontend/src/features/resources/batteryVisit.test.ts` must keep passing. No new component unit test is required for the rendered size because jsdom does not perform CSS layout or compute the SVG screen CTM; the durable automated regression is the real-browser effective-size measurement above. If the implementation changes label markup and an existing assertion depends on it, update only that assertion while keeping every chart contract assertion.
- `chart-typography-documentation-review`: update `frontend/SPEC.md` as described in Scope and contract, then search `frontend/SPEC.md` for `font`, `viewBox`, `chart`, and `label` and confirm no contradictory chart typography statement remains. If another tracked specification outside the execution profile has a stale chart typography statement, record it as follow-up work instead of editing it. Record the exact search command and result in the handoff.
- Retain these exact screenshot files under the active run folder's `evidence/` directory (replace `<run-id>` with that folder's actual ID; readers resolve the same run-folder basename under `harness/archive/runs/` when the active path is absent) and cite each literal full path in the handoff; screenshots remain run evidence, not implementation-commit paths. Capture them with `captureTicketEvidence(cdp, evidenceDir, ...)` while `FLIGHTLOG_BROWSER_EVIDENCE_DIR` points to that `evidence/` directory: `harness/runs/<run-id>/evidence/chart-typography-statistics-1280x900.png` — ADMIN `/statistics` at 1280x900 showing chart captions, legends, axis labels, and data-table text readable at the surrounding page text size; `harness/runs/<run-id>/evidence/chart-typography-battery-health-1600x1000.png` — ADMIN `/batteries` Health view at 1600x1000 showing the full-width chart with axis labels and legend text at the readable surrounding page text size; `harness/runs/<run-id>/evidence/chart-typography-statistics-390x844.png` — ADMIN `/statistics` at 390x844 showing chart captions, legends, axis labels, and tables without page-level horizontal overflow.

Standard project checks:

- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check` with `FLIGHTLOG_BROWSER_EVIDENCE_DIR` set to the active run folder's `evidence/` directory. The browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- Profile checks: the execution profile lists `npm run browser-check` because the runner adds the automatic frontend typecheck, test, and build checks. Confirm every changed path stays inside the execution profile paths. No backend, API annotation, OpenAPI generation, or frontend API type generation is required because no API contract changes. No harness, gate, role, or template changes are part of this ticket; no harness gate self-test is required.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`.

## One-time manual verification

None. The real-browser rendered-size measurements at 390x844, 1280x900, and 1600x1000 and the retained screenshots verify the visual result. If the browser check cannot run, report the exact command and failure; do not claim visual verification.

## Acceptance criteria

1. At 390x844, 1280x900, and 1600x1000, every visible chart's caption renders at 20–24 CSS pixels, and every chart legend text, empty message, details summary, and data-table caption, header, and body text renders at 10–13 CSS pixels on every chart surface.
2. On every chart surface, every SVG tick and axis label renders at a fixed effective size of 10–13 CSS pixels (computed font size multiplied by the SVG screen CTM scale or equivalent rendered measurement), varies by at most 0.5 CSS pixels across the three viewports and chart widths, and does not scale when the rendered SVG width changes.
3. Chart layout, data, geometry, colors, battery identity styling including `useBatteryIdentity` default behavior, legends, captions, tables, accessibility, tooltip behavior, and other application typography remain unchanged, and no page-level horizontal overflow appears at the three measured viewports.
4. `frontend/SPEC.md` documents the chart text scale and non-scaling SVG label behavior with no contradictory statement, all standard frontend checks and `npm run browser-check` pass, the listed screenshot files exist and are cited in the handoff, and no backend, API, OpenAPI, generated type, dependency, or role/permission change is present.

## Optional: Specification changes

`frontend/SPEC.md` may change in the chart descriptions to document that chart text uses the surrounding UI text scale and that SVG tick and axis labels render at a fixed CSS pixel size independent of chart width, as described in Scope and contract. Do not change metric definitions, API rules, permissions, or unrelated product behavior. No other specification change is required.
