# Feature-T39. Show all-battery health charts in full-width tabs

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "docs/SPEC.md",
    "frontend/SPEC.md",
    "frontend/src/features/batteries/BatteryHealthChart.vue",
    "frontend/src/features/batteries/BatteryHealthView.test.ts",
    "frontend/src/features/batteries/BatteryHealthView.vue",
    "frontend/src/features/batteries/batteryHealth.test.ts",
    "frontend/src/features/batteries/batteryHealth.ts",
    "frontend/src/features/resources/ResourceListView.test.ts",
    "frontend/src/features/resources/batteryVisit.test.ts",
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

The health overview currently puts all all-battery charts into a multi-column grid. The charts are too small to read well. The owner asked to show the graphs for all selected batteries at full width in a tabbed container with one tab per chart, to allow colors in addition to fill styles and symbols, and to use the same style and symbol for one battery in every graph. The charts remain read-only for `ADMIN`, `PILOT`, and `VIEWER`, and all existing filter, data, and accessibility behavior stays.

## Scope and contract

- This ticket changes the layout and series styling of the all-battery charts in the `/batteries` Health view and the shared chart component and helpers. It does not change the battery health metrics, trendline rules, box statistics, health scoring, filters, data loading, List view, battery register columns or search, battery detail summary layout, battery detail Health summary cell or `Battery health` charts, APIs, backend, or permissions.
- Prerequisites: Feature-T36, Feature-T37, and Feature-T38 are merged. This ticket lays out the eight all-battery charts that remain after Feature-T38 moved the selected-battery charts to the battery detail page, and it must preserve the Feature-T36 register, Feature-T37 battery detail summary, and Feature-T38 battery detail `Health` summary cell and `Battery health` charts.
- Replace the multi-column chart grid for the all-battery charts with one tabbed container. It has exactly one tab for each all-battery chart, in the existing order and with the exact chart title as its accessible name: `Pre-charge voltage by charge level`, `Overall pre-charge voltage trend`, `Normalized resistance over time`, `Normalized resistance distribution`, `Cell voltage difference over time`, `Cell voltage difference distribution`, `Resistance imbalance over time`, and `Health score over time`. Keep the section heading `All selected batteries` and the existing filter, summary, validation, loading, error, empty, no-matching-battery, and `Reset filters` behavior. When there are no matching batteries or the capacity filters are invalid, show the existing state and no chart panels or chart tabs.
- Show only one chart panel at a time. The selected chart panel and its figure must use the full width of the health content area at desktop and mobile widths, with no narrow multi-column grid. The rendered SVG chart width must fill the panel and have non-zero width and height, and the page must have no page-level horizontal overflow at 1280x900 and 390x844. Keep each chart as a read-only inline SVG figure with its existing caption, SVG title and description, visible legend, accessible data table, chart-specific empty state, and finite coordinates with no `NaN` or `Infinity`.
- Use accessible tabs. The tab list has `role="tablist"` and an accessible label such as `All selected batteries charts`. Each tab has `role="tab"`, the exact chart title as its accessible name, `aria-selected` set to `true` only for the active tab, `aria-controls` pointing to its panel, and roving `tabindex` (`0` for the active tab and `-1` for the others). Each panel has `role="tabpanel"` and is labelled by its tab. The first tab is selected by default. Selecting a tab by pointer or activation shows its chart panel and hides the other panels from view and from the accessibility tree. Left and Right arrows move focus and selection to the previous or next tab and wrap at the ends; Home selects the first tab and End selects the last tab; Tab moves focus from the tab list to the active panel or next focusable content. Keep the selected tab while filters change and data updates inside the view, including after `Reset filters` and after a successful retry, and keep the tab list and active panel usable after retry or reset.
- Assign each battery a stable visual identity that includes a color in addition to the existing marker shape, trendline dash pattern, and box hatch pattern. Use a palette of at least eight distinguishable colors and map the identity deterministically from the battery record, cycling the palette and other styles when more batteries are shown. Use a stable record value such as the battery ID for this mapping, and do not derive the identity from the battery's index in the matching list or among the currently plotted series, so a battery keeps the same color, marker shape, trendline dash, and box pattern in every all-battery chart and legend where it appears, including when another battery is skipped in a chart because it has no resistance or no health score, when filters change, or when another battery is added or removed. Scatter points and per-battery trendlines use the battery identity color and shape or dash; box fills and patterns use the battery identity color and pattern; legend markers use the same color and glyph. The overall trendline in `Overall pre-charge voltage trend` stays a distinct non-battery style and does not take a battery identity. Colors are supplementary: marker shapes, dashes, patterns, legend text, and data tables must still distinguish series when colors are ignored. Reuse existing application text colors and surfaces for all text; add no chart library, dependency, or new text color without a contrast check of at least 4.5:1 against its surface. Keep the Feature-T38 battery detail `Battery health` charts (`Per-cell resistance over time`, `Per-cell voltage deviation over time`, and `Health score over time`) working unchanged; any shared component API change must keep their existing render and marker behavior by default.
- Update `docs/SPEC.md` and `frontend/SPEC.md` for the tabbed full-width all-battery charts, the tab keyboard behavior, the supplementary color palette, the stable per-battery style identity, and the preserved non-color series identification. Remove contradictory statements that require a chart grid or forbid color for series. Keep the Feature-T36 register, Feature-T37 detail summary, and Feature-T38 battery detail `Health` summary cell and `Battery health` chart statements consistent and unchanged; do not change metric, scoring, filter, or battery detail rules.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T39.md`
- `harness/tickets/done/Feature-T39.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `docs/SPEC.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`

The frontend source and test paths are covered by the built-in `frontend/src/` allowance. The listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `battery-health-tabs-component`: in `frontend/src/features/batteries/BatteryHealthView.test.ts` and `frontend/src/features/resources/ResourceListView.test.ts`, assert the Health view renders one tab list with eight tabs in the exact chart title order, the first tab is selected by default, each tab and panel has valid accessible names and `aria-selected`, `aria-controls`, `aria-labelledby`, and roving `tabindex` relationships, and only the selected chart figure is visible and exposed. Assert pointer activation and Left, Right, Home, and End keys select the expected tab and chart, filters update the active chart, and the selected tab persists across filter changes, `Reset filters`, retry, and transitions through invalid-capacity, no-match, loading, error, and empty states while those states keep the existing behavior. Assert each selected chart keeps its caption, SVG title and description, legend, data table, chart-specific empty state, and finite geometry.
- `battery-health-series-identity-component`: in `frontend/src/features/batteries/BatteryHealthView.test.ts`, `frontend/src/features/batteries/batteryHealth.test.ts`, and `frontend/src/features/resources/batteryVisit.test.ts`, use a dataset where one battery has no resistance values and another has null health scores. Activate every all-battery tab and assert one battery uses the same color and marker shape or trendline dash in scatter charts and the same color and box pattern in box charts, in every chart and legend where it appears; assert another battery uses a different identity; and assert that changing filters or removing a skipped battery does not change a remaining battery's identity. Assert colors are present on scatter points or trendlines, box patterns or strokes, and legend markers, while marker shapes, patterns, and legend text still identify series without color. Assert the overall trendline keeps its distinct style and the eight-chart order and metric values are unchanged. Assert the battery detail `Per-cell resistance over time`, `Per-cell voltage deviation over time`, and `Health score over time` charts in `batteryVisit.test.ts` still render their existing figures, legends, marker shapes and glyphs, and data tables without battery-identity styling.
- `battery-health-tabs-browser`: update the named browser scenarios `battery-health-admin`, `battery-health-pilot`, `battery-health-viewer`, and `battery-health-null-score` and their shared helper in `frontend/tools/browser-check.mjs`. Assert the Health view has eight tabs with the exact titles, only one chart figure visible and exposed at a time, valid tab and panel ARIA state, and that pointer activation and real browser keyboard input (CDP input, not synthetic DOM events) for Enter or Space activation, ArrowRight and ArrowLeft with wrap at both ends, Home, and End change the focused and selected tab and the visible chart title, legend, and data table. Observe focus and `tabindex` before and after each key action, and assert that Tab moves focus out of the tab list to the active panel or next focusable content. Activate the relevant tab before reading its chart. At 1280x900 and 390x844 assert the active figure width matches the health content width within 2 CSS pixels, the SVG has non-zero geometry, and the page has no horizontal overflow. For at least two charts assert the same synthetic battery has the same computed color and marker or pattern identity across the charts and legends. Assert the health score tab skips the synthetic null score without treating it as zero, filters update the active chart, Reset filters restores the default data, and the existing Feature-T36 register and Feature-T38 battery detail Health summary cell and `Battery health` chart assertions still pass with the List view unchanged. Keep existing guide capture names and browser scenario names unchanged.
- `battery-health-tabs-documentation-review`: review `docs/SPEC.md` and `frontend/SPEC.md` against the implemented tabbed layout, keyboard behavior, color and style identity, and preserved non-color identification. Confirm no contradictory grid, full-width, or color statement remains and that the Feature-T36 register, Feature-T37 detail summary, and Feature-T38 battery detail `Health` summary cell and `Battery health` chart statements remain consistent. Record the review evidence in the handoff.
- Retain these exact screenshot files under the active run folder's `evidence/` directory (replace `<run-id>` with that folder's actual ID) and cite each literal full path in the handoff; screenshots remain run evidence, not implementation-commit paths: `harness/runs/<run-id>/evidence/battery-health-tab-scatter-1280x900.png` — ADMIN `/batteries` Health view at 1280x900 with `Pre-charge voltage by charge level` selected showing the tab list and full-width scatter chart; `harness/runs/<run-id>/evidence/battery-health-tab-box-1280x900.png` — ADMIN `/batteries` Health view at 1280x900 with `Normalized resistance distribution` selected showing the full-width box chart and colored patterns and legend; `harness/runs/<run-id>/evidence/battery-health-tab-mobile-390x844.png` — ADMIN `/batteries` Health view at 390x844 showing the tab list and full-width chart without page-level horizontal overflow.

Standard project checks:

- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- No backend, API annotation, OpenAPI generation, or frontend API type generation is required because no API contract changes.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`.
- Documentation review: inspect the three retained screenshots at their listed viewports and states. Confirm the tab list, full-width chart panels, consistent colors and symbols, and narrow layout; record any mismatch with the screenshot path and failing element.

## One-time manual verification

None. The configured real-browser check verifies tab semantics, keyboard selection, full-width geometry, consistent series identity, and desktop and narrow layout. If the browser check cannot run, report the exact command and failure; do not claim visual verification.

## Acceptance criteria

1. The Health view shows the eight all-battery charts in one tabbed container, one tab per chart, with only the selected chart visible at full width and no page-level horizontal overflow at desktop and mobile widths. `battery-health-tabs-component` and `battery-health-tabs-browser` verify this.
2. Tabs have valid accessible names and relationships, default to the first chart, and support pointer and real keyboard Left, Right, Home, and End selection with wrap and Tab focus leaving the tab list while preserving the selected tab through filter changes, reset, retry, and existing loading, error, invalid, and no-match states. `battery-health-tabs-component` and `battery-health-tabs-browser` verify this.
3. Each battery keeps the same color, marker shape, trendline dash, and box pattern across every all-battery chart and legend where it appears; changing filters or removing another battery does not change a remaining battery's identity; colors are supplementary to symbols and patterns; the overall trendline stays distinct; and the Feature-T38 battery detail charts remain unchanged. `battery-health-series-identity-component` and `battery-health-tabs-browser` verify this.
4. Existing metric values, filter behavior, null-score skipping, chart accessibility, guide capture names, List view behavior including the Feature-T36 register columns and health cell, Feature-T37 battery detail summary layout, and Feature-T38 battery detail `Health` summary cell and `Battery health` charts remain unchanged. Existing frontend checks and browser scenarios pass.
5. The listed specifications match the tabbed and colored chart behavior with no contradictory statement, the three named screenshot files exist and are cited in the handoff, and frontend typecheck, tests, production build, and the configured browser check pass.

## Optional: Specification changes

`docs/SPEC.md` and `frontend/SPEC.md` may change as described above. Keep metric, scoring, battery detail, and filter rules consistent and do not change backend or shared product rules that do not conflict with this layout and style change.
