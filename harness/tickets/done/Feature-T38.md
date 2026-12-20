# Feature-T38. Show battery health and per-battery charts on the battery detail page

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "docs/SPEC.md",
    "docs/user-guide-content/admin.md",
    "docs/user-guide-content/pilot.md",
    "docs/user-guide-content/viewer.md",
    "frontend/SPEC.md",
    "frontend/src/features/batteries/BatteryHealthView.test.ts",
    "frontend/src/features/batteries/BatteryHealthView.vue",
    "frontend/src/features/batteries/batteryHealth.test.ts",
    "frontend/src/features/batteries/batteryHealth.ts",
    "frontend/src/features/resources/ResourceDetailView.vue",
    "frontend/src/features/resources/ResourceListView.test.ts",
    "frontend/src/features/resources/batteryVisit.test.ts",
    "frontend/src/features/resources/modelPilotSharing.test.ts",
    "frontend/src/features/resources/modelTypeAndImage.test.ts",
    "frontend/src/features/resources/resourceDetailLayout.test.ts",
    "frontend/tools/browser-check.mjs",
    "frontend/tools/user-guide.node-test.mjs"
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

The battery health overview has a `Selected battery` selector and three single-battery charts in addition to the all-battery charts. The owner asked to move that selected-battery health display from the health overview to the battery detail view. Feature-T36 added the structured register health cell, and Feature-T37 simplified the battery detail summary, but the battery detail page does not show the battery's current health summary today even though the battery response carries the score, status, and trend. The battery detail page should show the current health summary and the per-battery charts for that battery, while the health overview keeps comparing the filtered battery set. The detail `Health` cell must match the Feature-T36 register health cell presentation and accessible names; this ticket does not change the register. All authenticated roles can read battery and charge data, so the health summary and charts are read-only for `ADMIN`, `PILOT`, and `VIEWER`.

## Scope and contract

- This ticket changes the `/batteries` Health view, the `/batteries/:id` battery detail view, the shared battery health helpers, and related documentation and checks. It does not add a backend endpoint or change OpenAPI, battery list columns or search, battery data mutation behavior, authorization, or other resource detail views.
- Prerequisites: Feature-T36 (searchable battery register and structured health column) and Feature-T37 (battery detail summary layout) are merged. Keep the Feature-T36 battery register and its structured health cell unchanged, and keep the Feature-T37 battery badges, combined `C-ratings` cell, status badge placement, and edit icon unchanged.
- Remove the selected-battery display from the `BatteryHealthView`: remove the `Selected battery` heading and `.selected-battery-label`, the `#battery-health-battery` selector and its wrapping `.battery-selector-field`, its loading and no-match options and disabled states, the selected-battery state, selection watcher, and the three single-battery chart figures `Per-cell resistance over time`, `Per-cell voltage deviation over time`, and the selected-battery `Health score over time`. Remove the now unused selector-only helpers `batteryHealthBatteryLabel`, `BatterySelectorOption`, `batteryHealthSelectorOptions`, `resolveSelectedBattery`, and the private `statusLabel` helper, plus their imports and unit tests. Keep the `perCellResistanceSeries` and `perCellVoltageDeviationSeries` helpers because the battery detail charts reuse them. Keep the Health view load, retry, loading, error, empty-data, no-matching-battery, invalid-capacity, filter validation, `Showing N of M batteries`, and `Reset filters` behavior. Keep the all-battery view driven by the matching battery set from the filters and keep all eight all-battery charts unchanged, including the single all-battery `Health score over time` chart and its null-score skipping.
- On the battery detail page, add a `Health` detail cell to the `.detail-grid` summary for every role. Read the current health summary from `BatteryResponse.health` (`score`, `status`, `trend`). Match the structured health presentation and accessible names of the Feature-T36 battery register cell: when health data is missing, `score` is null, or `status` is `UNKNOWN`, show the visible text `Unknown`; otherwise show the humanized `Good`, `Fair`, or `Poor` status badge, the integer score text, and a trend icon with the exact accessible name `Trend: Improving`, `Trend: Declining`, `Trend: Stable`, or `Trend: Unknown`. Do not rely on color alone and do not add new text colors without checking 4.5:1 contrast against the surface. Keep the other battery detail cells and the Feature-T37 badge summary unchanged.
- On the battery detail page, add a read-only `Battery health` section for the current battery with three chart figures titled `Per-cell resistance over time`, `Per-cell voltage deviation over time`, and `Health score over time`. Use the existing shared chart component and the same metric and series rules as the Health view, including `perCellResistanceSeries`, `perCellVoltageDeviationSeries`, and `batteryHealthScoreSeries`; the current battery fields plus all loaded charges must supply their input. The charts must analyze the battery's complete charge history, not only the charges shown on the current charge-history page. Load all pages of the existing paginated `GET /api/batteries/{id}/charges` operation by following `totalPages` with the existing `charges` client call, and compute metrics from the battery's `id`, `name`, `cellCount`, `capacity`, `status`, `pilots`, and all loaded charges. Do not add a page-size parameter, a new API operation, or change OpenAPI. Keep the existing server-paginated charge-history list and its pagination behavior unchanged; the charts may load all pages separately or reuse an all-pages result, but they must not truncate at the page size.
- The detail health summary and charts load and refresh with the authoritative battery record. After a successful edit or charge that refreshes the battery, refresh the health summary and complete chart data from the refreshed record and charge pages. Ignore obsolete chart or charge responses after navigation to another battery or after a newer load starts, clear the previous battery's chart data when navigation starts, and do not show a stale battery's health data after reselection. Show a visible loading state while the complete chart data loads, a visible error with retry when loading the complete charge pages fails, and the existing chart-specific empty states when the battery has no charges, no resistances, or no scored charges. Missing resistances and null health scores are skipped only by their matching charts and are never treated as zero or omitted from the data table rule.
- Each detail chart remains an accessible read-only inline SVG figure with a caption, SVG title and description, visible text legend, accessible data table, chart-specific empty state, finite coordinates with no `NaN` or `Infinity`, and no page-level horizontal overflow at desktop and mobile widths. The detail health section does not add create, edit, charge, retire, or association controls; existing detail controls, role visibility, and the Feature-T37 summary layout remain unchanged.
- Update `docs/SPEC.md` and `frontend/SPEC.md` so the Health view description no longer includes a selected-battery selector or single-battery charts, including the `docs/SPEC.md` scoring paragraph that names all-battery and single-battery `Health score over time` charts, and the battery detail description includes the `Health` summary and the complete-history `Battery health` charts with their loading, error, and empty states. Update `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md` so users are directed to the battery detail page for the per-battery `Health score over time` chart and to the Health view for the filtered all-battery comparison. Update `frontend/tools/user-guide.node-test.mjs` assertions to match the revised guide wording, retained browser scenario names, and any changed battery detail capture crop expectations. Keep guide capture names and scenario names unchanged; adjust battery detail capture crops to include the new health display when needed.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T38.md`
- `harness/tickets/done/Feature-T38.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `docs/SPEC.md`
- `docs/user-guide-content/admin.md`
- `docs/user-guide-content/pilot.md`
- `docs/user-guide-content/viewer.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`

The frontend source and test paths are covered by the built-in `frontend/src/` allowance. The listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `battery-health-view-removal-component`: update `frontend/src/features/batteries/BatteryHealthView.test.ts`, `frontend/src/features/resources/ResourceListView.test.ts`, and `frontend/src/features/batteries/batteryHealth.test.ts`. Assert the Health view renders the eight all-battery charts and no `#battery-health-battery` selector, no `Selected battery` heading or label, no `Per-cell resistance over time` or `Per-cell voltage deviation over time` figure, and exactly one `Health score over time` figure. Assert filters still update the all-battery charts, `Showing N of M batteries`, `Reset filters`, invalid capacity, no-match, loading, error with retry, and empty-data states unchanged, and filter changes start no new API request. Assert all-battery health scores still skip null scores and filter changes still work for `ADMIN`, `PILOT`, and `VIEWER`. Remove the selector-only helper tests for `batteryHealthBatteryLabel`, `batteryHealthSelectorOptions`, and `resolveSelectedBattery` when the helpers are removed.
- `battery-detail-health-summary-component`: in `frontend/src/features/resources/resourceDetailLayout.test.ts` and `frontend/src/features/resources/batteryVisit.test.ts`, render battery detail with known `GOOD`, `FAIR`, `POOR`, unknown status, null score, and missing health data. Assert the `Health` detail cell exists for every role, shows visible `Unknown` for unknown cases, and for known cases shows the visible status badge, exact integer score, and trend indicator with accessible name `Trend: Improving`, `Trend: Declining`, `Trend: Stable`, or `Trend: Unknown`. Update the existing exact battery detail grid label assertion in `resourceDetailLayout.test.ts` to include `Health` while keeping the Feature-T37 badge, combined `C-ratings`, and status placement expectations. Assert no new controls appear and existing edit, charge, retirement, and association behavior remains.
- `battery-detail-health-charts-component`: in `frontend/src/features/resources/batteryVisit.test.ts` (and `resourceDetailLayout.test.ts` as needed), mock the existing `charges` operation with multiple pages and assert the detail view loads every page for chart metrics. Assert the `Battery health` section renders exactly `Per-cell resistance over time`, `Per-cell voltage deviation over time`, and `Health score over time` figures with accessible captions, SVG titles and descriptions, legends, data tables, and finite geometry. Assert values and cell rows from a later charge page reach the chart data tables, missing resistances and null health scores are skipped only by the matching charts, a battery with no charges shows chart-specific empty states, an all-pages charge failure shows an error with retry, and a stale chart response after battery A to B to A is ignored while the current battery's chart read is still pending. Assert the charge-history list still shows only its current server page and its pagination controls still work. Assert a successful charge or edit refreshes the authoritative health summary and charts. Keep the existing battery detail tests in `modelTypeAndImage.test.ts` and `modelPilotSharing.test.ts` passing; update their `charges` mocks and refresh call-count expectations where the new chart page loading changes them without weakening their lifetime-cycle, recorded-entry, C-ratings, charge-history, and focus assertions.
- `battery-detail-health-browser`: update the named browser scenarios `battery-health-admin`, `battery-health-pilot`, `battery-health-viewer`, and `battery-health-null-score` in `frontend/tools/browser-check.mjs`. Assert the Health view renders the eight all-battery charts without the selected-battery selector, selected-battery label, or single-battery chart figures. Open the synthetic battery detail page as each role and assert the `Health` summary cell and the `Battery health` section with the three chart figures, accessible names, legends, data tables, and non-zero rendered geometry. Assert no page-level horizontal overflow and usable chart widths at 1280x900 and 390x844. Assert the null-score scenario skips the synthetic null health score in the Health view all-battery score chart and in the detail `Health score over time` chart without treating it as zero. Update the existing battery detail summary helper and scenarios, including `assertBatteryDetailSummaryLayout` expected cell labels and the `battery create and charge`, `battery charge and retirement`, and `permitted charged battery record` scenarios, for the new `Health` cell and `Battery health` section. Update the battery detail crop expectations in `frontend/tools/user-guide.node-test.mjs` when a crop changes. Assert existing battery edit, charge, retire, association, list, and guide capture scenarios still pass, and keep existing capture and scenario names.
- `battery-detail-health-documentation-review`: review `docs/SPEC.md`, `frontend/SPEC.md`, `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md` against the implemented behavior. Confirm no statement says the Health view has a selected-battery selector or single-battery charts, including the `docs/SPEC.md` scoring paragraph, and that the battery detail health summary, complete-history charts, loading, error, and empty states are consistent. Run `frontend/tools/user-guide.node-test.mjs` through the configured Node test target after updating its assertions and record the review evidence in the handoff.
- Retain these exact screenshot files under the active run folder's `evidence/` directory (replace `<run-id>` with that folder's actual ID) and cite each literal full path in the handoff; screenshots remain run evidence, not implementation-commit paths: `harness/runs/<run-id>/evidence/battery-detail-health-desktop-1280x900.png` — ADMIN `/batteries/:id` at 1280x900 for a battery with scored charges showing the `Health` summary cell and the `Battery health` charts; `harness/runs/<run-id>/evidence/battery-detail-health-mobile-390x844.png` — the same battery detail at 390x844 showing the health summary and charts without page-level horizontal overflow; `harness/runs/<run-id>/evidence/battery-health-view-no-selected-battery-1280x900.png` — ADMIN `/batteries` Health view at 1280x900 showing the all-battery charts and no selected-battery selector.

Standard project checks:

- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- No backend, API annotation, OpenAPI generation, or frontend API type generation is required because no API contract changes.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`.
- Documentation review: inspect the three retained screenshots at their listed viewports and states. Confirm that the detail health summary and charts render, the Health view has no selected-battery display, and the mobile view has no page-level horizontal overflow; record any mismatch with the screenshot path and failing element.

## One-time manual verification

None. The configured real-browser check verifies the role views, health summary, chart geometry, accessible names, and desktop and narrow layout. If the browser check cannot run, report the exact command and failure; do not claim visual verification.

## Acceptance criteria

1. The Health view has no selected-battery selector, heading, label, or single-battery charts, keeps all eight all-battery charts and all filter, reset, validation, loading, error, empty, and no-match behavior, and starts no new request on filter changes. `battery-health-view-removal-component` and `battery-detail-health-browser` verify this.
2. Battery detail shows a `Health` summary cell for every role with known badge, score, and accessible trend icon and with visible `Unknown` for unknown health, while the Feature-T37 battery badge summary, combined `C-ratings` cell, status badge placement, and edit icon remain unchanged. `battery-detail-health-summary-component` and `battery-detail-health-browser` verify this.
3. Battery detail shows the read-only `Battery health` section with `Per-cell resistance over time`, `Per-cell voltage deviation over time`, and `Health score over time`, using the complete charge history across all pages and preserving missing-resistance and null-score skipping, empty states, loading, error with retry, stale-response handling, and refresh after successful charge or edit. `battery-detail-health-charts-component` and `battery-detail-health-browser` verify this.
4. No new API operation, schema, authorization rule, or battery mutation control is added, and existing battery list, detail, edit, charge, retire, association, and other resource behavior remains unchanged, including the Feature-T37 battery badge summary and combined `C-ratings` cell. Existing frontend checks and browser scenarios pass.
5. The listed specifications and role guides match the new health split with no contradictory statement, the three named screenshot files exist and are cited in the handoff, and frontend typecheck, tests, production build, and the configured browser check pass.

## Optional: Specification changes

`docs/SPEC.md`, `frontend/SPEC.md`, `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md` may change as described above. Keep battery health metric, scoring, and list rules consistent and do not change backend or shared product rules that do not conflict with this change.
