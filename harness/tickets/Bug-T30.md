# Bug-T30. Align model detail activity charts with pilot detail charts

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "frontend/src/features/resources/ResourceStatisticsSection.vue",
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

The pilot detail activity charts and the model detail activity charts render in the same read-only `Flight statistics` section, but the model detail charts are much smaller. Pilot detail activity uses `FlightTimeline` with the calendar heatmap and the two monthly bar charts in the two-column `.flight-timeline` grid. Model detail activity uses the two monthly bar charts in `.statistics-chart-grid`, but model-specific styles cap that grid at `560px` and reduce the chart padding and gap, so the model charts are narrower and more compact than the pilot charts. Make the model detail activity charts use the same larger chart layout and sizing as the pilot detail activity charts while preserving the model compact summary and table styles.

### Source

Source: owner report: "The flight activity charts in the pilots detail view are much larger than in the models view. I like the bigger ones more. Please adapt."; baseline revision `6033275cfa5963ae971b5a8b348b351393662ee3` captured immediately before authoring this ticket. Feature-T47 (`harness/tickets/Feature-T47.md`, or `harness/tickets/done/Feature-T47.md` after closeout) and Bug-T29 (`harness/tickets/Bug-T29.md`, or `harness/tickets/done/Bug-T29.md` after closeout) are independent and may change chart components or chart typography; this ticket does not require either implementation and changes only the model detail chart layout sizing.

## Scope and contract

- In `frontend/src/features/resources/ResourceStatisticsSection.vue`, remove the model-specific chart sizing rules `.detail-statistics-models .statistics-chart-grid { max-width: 560px; }` and `.detail-statistics-models :deep(.statistics-chart) { padding: 10px; gap: 6px; }`. Do not change the shared `.statistics-chart-grid` two-column grid definition, the shared `.statistics-chart` presentation in `StatisticsBarChart.vue` and `FlightTimeline.vue`, or the shared responsive breakpoint rules. The model detail activity charts must then fill the same available two-column activity width and use the same chart padding and gap as the pilot detail monthly charts at the same viewport.
- Keep every other model detail compact style and content unchanged: `.detail-statistics-models h3` margins, the `.statistics-grid` and compact `.statistics-cell` summary cells, `.model-summary-layout`, the `Flights per pilot` table, `.statistics-table-wrap` spacing and table cell padding, the top airfields table, the `Showing top 5 of N` note, empty states, headings, section order, loading and error states, stale-response protection, and request behavior. Keep every pilot detail element, including the `Flight calendar heatmap`, `FlightTimeline` structure, monthly charts, tables, legends, captions, axis labels, empty states, colors, and accessibility unchanged. Do not change chart data, chart component internals, chart geometry, API responses, backend code, roles, permissions, or the `useBatteryIdentity` behavior.
- Comparison baseline for the sizing fix: the pilot detail activity charts rendered in the same viewport with the same role and the same shared `StatisticsBarChart` component and chart titles. Hold the role, viewport, shared chart component, chart titles, and surrounding detail container width constant, and vary only the detail kind (pilot detail compared with model detail); figure width, padding, and gap are layout properties independent of the different monthly data values. At 1280x900 and at 390x844, for each of the two monthly bar chart figures, the model detail figure's rendered width must match the pilot detail figure's rendered width within a small 1 CSS pixel tolerance, and the model figure's computed padding, row gap, and column gap must match the pilot figure's computed values. No page-level horizontal overflow may appear on either detail page at either viewport.
- `frontend/SPEC.md` does not state the smaller model chart sizing at this baseline. Do not edit `frontend/SPEC.md` unless review finds a statement that describes smaller model chart sizing; record a stale statement found outside the execution profile as follow-up work instead of editing it in this ticket.
- No backend, API, OpenAPI, generated type, data, role, permission, dependency, or chart internals change is part of this ticket.
- Prerequisites: None.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T30.md`
- `harness/tickets/done/Bug-T30.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `frontend/tools/browser-check.mjs`

The frontend source path is covered by the built-in `frontend/src/` allowance. The listed additional path is a supported exact declaration in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `model-detail-chart-geometry-browser` in `frontend/tools/browser-check.mjs`: extend the existing `verifyPilotModelStatisticsRole` helper used by the named scenarios `pilot-model-statistics-admin` and `pilot-model-statistics-viewer`, or add a focused helper invoked from both scenarios, without adding a new scenario and without changing existing scenario names. At 1280x900 and at 390x844, after `waitForDetailStatisticsLoaded` and the page-entry animation and layout settle, measure on the pilot detail page and the model detail page the `figure[data-chart-title="Monthly flights"]` and `figure[data-chart-title="Monthly flight hours"]` elements. For each figure record `getBoundingClientRect().width` and the computed `paddingLeft`, `paddingTop`, `rowGap`, and `columnGap` values; fail with the role, viewport, detail kind, chart title, figure width, computed padding and gap values, and page overflow state when any measured element is missing or its geometry is non-finite or not positive. After both details have been measured at a viewport, assert for both chart titles that the absolute difference between the model detail figure width and the pilot detail figure width is at most 1 CSS pixel and that the model figure's computed padding values and row and column gap values match the pilot figure's values within 0.5 CSS pixels. Assert `document.documentElement.scrollWidth` and `document.body.scrollWidth` are at most `innerWidth` on both detail pages at both viewports. Restore the viewport to 1280x900 and the scroll position after measurement so all later assertions in each scenario still pass. Keep the existing statistics headings, links, cells, `assertChartAccessibility`, table rows, hidden-airfield privacy checks, request-count checks, and existing evidence captures in both scenarios passing and unchanged.
- No jsdom component test is added for the chart width and padding because jsdom does not perform CSS grid layout; the real-browser geometry assertion above is the durable regression. Existing component tests in `frontend/src/features/resources/ResourceStatisticsSection.test.ts` must keep passing unchanged for chart titles, data tables, cells, empty states, loading, error, and stale-response behavior.
- `model-chart-layout-documentation-review`: review `frontend/SPEC.md` for statements about model detail chart sizing or compact model charts. It does not document the smaller model chart sizing at this baseline; confirm no stale sizing statement remains. If one exists, record it as follow-up work instead of editing `frontend/SPEC.md` in this ticket. Record the search command and result in the handoff.
- Automated browser geometry assertions at both viewports verify the sizing fix; additional retained screenshots are not required because no visual-only property remains.

Standard project checks:

- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- Profile checks: the execution profile lists `npm run browser-check` because the runner adds the automatic frontend typecheck, test, and build checks. Confirm every changed path stays inside the execution profile paths. No backend, API annotation, OpenAPI generation, frontend API type generation, dependency, or role/permission change is part of this ticket; no harness gate self-test is required.
- No implementation Markdown file changes are required. If any Markdown file is changed, run `git diff --check` and inspect the changed text for malformed structure, and before a commit containing Markdown files confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`.

## One-time manual verification

None. The named real-browser geometry assertions at 1280x900 and 390x844 verify the chart width parity, computed padding and gap parity, and absence of horizontal overflow on both role scenarios. If the browser check cannot run, report the exact command and failure; do not claim visual verification.

## Acceptance criteria

1. At 1280x900 and 390x844, for both `Monthly flights` and `Monthly flight hours`, the model detail chart figure width matches the pilot detail chart figure width within 1 CSS pixel and the model figure's computed padding values and row and column gap values match the pilot figure's values within 0.5 CSS pixels. `model-detail-chart-geometry-browser` verifies this for the `ADMIN` and `VIEWER` role scenarios.
2. The model-specific `max-width: 560px` chart grid cap and compact chart padding and gap rules are removed, while the model compact summary cells, `Flights per pilot` table, top airfields table, other compact model styles, chart titles, legends, data tables, empty states, colors, identity, and all pilot detail charts and heatmap remain unchanged.
3. Neither detail page shows page-level horizontal overflow at 1280x900 or 390x844, existing component tests keep passing, and all frontend checks and `npm run browser-check` pass.
4. No backend, API, OpenAPI, generated type, data, role, permission, dependency, or chart internals change is present, and the `frontend/SPEC.md` review records no stale model chart sizing statement or records an exact follow-up.

## Optional: Specification changes

None. `frontend/SPEC.md` does not state the smaller model chart sizing at this baseline; update it only if review finds such a statement, and otherwise record a stale statement as follow-up work outside this execution profile.
