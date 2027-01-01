# Bug-T34. Derive battery-health chart series colors from the theme

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "frontend/src/features/batteries/batteryHealth.ts",
    "frontend/src/features/batteries/batteryHealth.test.ts",
    "frontend/src/features/batteries/BatteryHealthChart.vue",
    "frontend/src/features/batteries/BatteryHealthChart.test.ts",
    "frontend/src/features/batteries/BatteryHealthView.test.ts",
    "frontend/src/style.css",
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

The theme applies to every chart series, chart legend, and chart mark. The all-battery health charts still use one hardcoded eight-color palette in `frontend/src/features/batteries/batteryHealth.ts`, so their legend, points, trendlines, boxes, and box patterns do not change with the selected theme and do not use dark-theme series colors. The chart series colors must follow the resolved theme while preserving the exact existing light-theme colors and the non-color battery identity clues.

### Source

Source: Run `Feature-T60-20261231-1717`, `evaluation-1.md` `## Findings` OUT OF SCOPE entry and `evaluation-2.md` `## Findings` OUT OF SCOPE entry (if the active run folder is absent, read the same run-folder basename under `harness/archive/runs/Feature-T60-20261231-1717/`): "`frontend/src/features/batteries/batteryHealth.ts` lines 31-38 keep a hardcoded battery series color palette (`#1d4ed8`, `#b91c1c`, `#15803d`, `#7e22ce`, `#a16207`, `#0e7490`, `#be185d`, `#4d7c0f`) and the file is outside the Feature-T60 execution profile. Evidence status: demonstrated by source inspection (`frontend/src/features/batteries/batteryHealth.ts` lines 31-38; `frontend/src/features/batteries/BatteryHealthChart.vue` binds `item.color`/`marker.color` inline). ... The battery-health chart series therefore stay not theme-derived in dark theme." At baseline revision `756c605fa041fca57e121965c7f22edd33077ffb`: `frontend/src/features/batteries/batteryHealth.ts:30-39` defines the eight-color palette, `frontend/src/features/batteries/batteryHealth.ts:65-80` derives the color index and other identity fields from the battery ID, `frontend/src/features/batteries/BatteryHealthChart.vue:267-293` returns the identity color to the legend and chart marks, and `frontend/SPEC.md:180` requires the chosen theme to cover chart series and legends with dark-theme legend text contrast of at least 4.5:1 and non-text chart mark contrast of at least 3:1 while preserving existing light-theme computed colors.

## Scope and contract

- Keep the exact existing light-theme series palette and order: `#1d4ed8`, `#b91c1c`, `#15803d`, `#7e22ce`, `#a16207`, `#0e7490`, `#be185d`, `#4d7c0f`. In light theme, the battery-health legend glyph, point fill and stroke, trendline stroke, box stroke, box pattern stroke, and box pattern fill use these exact series colors.
- In dark theme, use theme-derived series colors for the same parts. Keep at least eight distinct series colors and keep the battery-ID cycling unchanged. Every dark-theme series color must meet at least 4.5:1 contrast against the dark chart surface `#18231d` for the 13-pixel legend glyph, and every solid series mark must meet at least 3:1 against that surface. No exact dark-palette hex values are fixed beyond these contrast and distinctness requirements.
- The series color for a battery must follow the currently resolved theme (`LIGHT`, `DARK`, or `SYSTEM`) and change when the resolved theme changes while the battery Health view stays open, without a reload. The battery's color index, marker shape, marker glyph, dash pattern, box pattern index, data table, tooltip content, and every other non-color identity clue remain unchanged across themes, tabs, and filters.
- Any new battery-health series color tokens in the shared stylesheet must affect only the battery-health chart series. Do not change the computed colors, styles, or layout of other views, controls, chart components, the sidebar, or the light-theme page. The battery detail charts that do not enable `useBatteryIdentity` must keep their existing figures, legends, marker glyphs, data tables, and default styling unchanged.
- Do not change backend code, API contracts, generated types, data, permissions, or dependencies. Do not change the chart layout, tooltip behavior, responsive behavior, or any text color outside the battery-health series marks and their legend glyphs.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T34.md`
- `harness/tickets/done/Bug-T34.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `frontend/tools/browser-check.mjs`

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- Update `frontend/src/features/batteries/batteryHealth.test.ts` so `battery visual identity` verifies the exact light palette in order, unique colors and cycling for battery IDs including `0` and `Number.NaN`, the dark palette's at least eight unique colors, and a contrast ratio of at least 4.5:1 between every dark series color and `#18231d`. Keep the existing shape, dash, and box-pattern assertions unchanged.
- Update `frontend/src/features/batteries/BatteryHealthChart.test.ts` and `frontend/src/features/batteries/BatteryHealthView.test.ts` so the old exact fixed-hex and `cssRgb` series-color assertions no longer require one hardcoded palette. Assert that the legend glyph, point fill and stroke, trendline stroke, box stroke, box pattern stroke, and box pattern fill use the series color resolved for the current theme; that changing to dark theme changes those series colors while the marker shape, glyph, dash, and box pattern remain unchanged; and that a chart mounted with `useBatteryIdentity` false stays unchanged without inline identity styling. If jsdom cannot compute a CSS custom property used by the implementation, assert the resolved token or theme value in the component test and keep the computed-color proof in the browser check.
- Extend the `battery-health-admin` scenario in `frontend/tools/browser-check.mjs` without renaming or removing the scenario. With the ADMIN preference in `SYSTEM`, open the battery Health view and read the computed colors of the visible legend markers, points, trendlines, boxes, and box patterns in light and dark themes using CDP `prefers-color-scheme` emulation. Assert the light computed colors match the exact light palette entries for the shown battery IDs, the dark computed colors match the dark palette entries, every dark legend glyph color has at least 4.5:1 contrast and every dark solid chart mark has at least 3:1 contrast against the computed `.battery-chart` background, and changing the emulated theme while the Health view stays open updates the series colors without a reload. Restore the emulated media setting when the check ends. Keep every existing battery-health scenario and guide capture passing.
- Retain these exact screenshot files under the active run folder's `evidence/` directory and cite each literal full path in the handoff; screenshots remain run evidence, not implementation-commit paths: `harness/runs/<run-id>/evidence/battery-health-light-1280x900.png` — ADMIN `/batteries` Health view at 1280x900 in light theme showing the selected chart with multiple battery series in its legend and plot; `harness/runs/<run-id>/evidence/battery-health-dark-1280x900.png` — ADMIN `/batteries` Health view at 1280x900 in dark theme showing the selected chart with multiple battery series in its legend and plot on the dark chart surface. An Evaluator fresh check rerun writes its own per-pass directory such as `evidence/evaluator-1/` instead of the shared folder.
- Standard project checks: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`; all must pass. The profile check runs `npm run browser-check`. No Markdown files change, so Markdown formatting does not apply; run `git diff --check`.

## One-time manual verification

- None.

## Acceptance criteria

- In light theme, battery-health chart legend glyphs, points, trendlines, boxes, and box patterns use the exact existing eight-color palette and the existing battery-ID cycling.
- In dark theme, battery-health chart series use at least eight distinct theme-derived colors that meet at least 4.5:1 contrast for legend glyphs and at least 3:1 contrast for solid chart marks against the dark chart surface `#18231d`.
- Changing the resolved theme while the battery Health view stays open updates the series colors without a reload, and marker shape, dash, glyph, box pattern, tooltip, table, filters, tabs, and other non-color clues stay unchanged.
- Other views, shared stylesheet controls, other charts, the sidebar, and battery detail charts without `useBatteryIdentity` remain unchanged. No backend, API, generated type, dependency, or layout change is present.
- From `frontend/`, `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check` pass, and `git diff --check` passes. The two named screenshots exist at the exact active-run-folder paths and the handoff cites them.

## Optional: Specification changes

None. The existing `Theme presentation` requirement in `frontend/SPEC.md` already covers chart series and legends; keep it unchanged.
