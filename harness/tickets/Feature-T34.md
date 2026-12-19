# Feature-T34. Show battery health charts for selected batteries

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/SPEC.md",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryHealthBatteryResponse.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryHealthController.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryHealthResponse.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryHealthService.java",
    "backend/src/test/java/com/flightlog/backend/BatteryHealthApiTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java",
    "docs/SPEC.md",
    "frontend/SPEC.md",
    "frontend/src/api/schema.d.ts",
    "frontend/src/api/schema.test.ts",
    "frontend/src/api/types.ts",
    "frontend/src/features/batteries/BatteryHealthChart.vue",
    "frontend/src/features/batteries/BatteryHealthView.test.ts",
    "frontend/src/features/batteries/BatteryHealthView.vue",
    "frontend/src/features/batteries/batteryHealth.test.ts",
    "frontend/src/features/batteries/batteryHealth.ts",
    "frontend/src/features/resources/ResourceListView.test.ts",
    "frontend/src/features/resources/ResourceListView.vue",
    "frontend/src/services/flightlogApi.test.ts",
    "frontend/src/services/flightlogApi.ts",
    "frontend/tools/browser-check.mjs"
  ],
  "checks": [
    {
      "cwd": "backend",
      "argv": ["./gradlew", "test"]
    },
    {
      "cwd": "backend",
      "argv": ["./gradlew", "checkstyleMain"]
    },
    {
      "cwd": "backend",
      "argv": ["./gradlew", "generateOpenApi"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "api:types"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "typecheck"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "test"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "build"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "browser-check"]
    },
    {
      "cwd": ".",
      "argv": [
        "make",
        "-o",
        "install",
        "format-markdown",
        "FILES=backend/SPEC.md docs/SPEC.md frontend/SPEC.md"
      ]
    },
    {
      "cwd": ".",
      "argv": ["git", "diff", "--check"]
    }
  ]
}
```

## Intent

Battery records and charge history show individual entries, but they do not show health trends over time. The legacy notebooks in `../batterylog` plot pre-charge voltage by charge level, normalized internal resistance over time, resistance distributions, cell voltage spread, and per-cell resistance. Pilots and administrators need similar read-only charts in FlightLog so they can compare packs, spot weak cells, and track degradation. The view must also let users select a subset of batteries with metadata filters such as `3s` or a capacity range instead of always plotting every battery. All authenticated roles can read battery and charge data, so the health view is read-only for `ADMIN`, `PILOT`, and `VIEWER`.

## Scope and contract

- Prerequisites: None. The feature uses existing battery and charge records, including imported legacy records.
- Add authenticated `GET /api/battery-health` in the battery package. Any authenticated `ADMIN`, `PILOT`, or `VIEWER` caller receives `200` with `application/json`; unauthenticated callers receive the standard `401` `ApiErrorResponse`. The operation has no query parameters and returns no `403` response.
- The response is a complete, unpaginated inventory of every battery and every charge. It includes retired batteries and batteries with no charges. Batteries are ordered by `id` ascending. Pilots inside each battery are ordered by `id` ascending. Charges inside each battery are ordered by `chargedAt` ascending; equal instants tie-break by `id` ascending. Do not truncate at the existing page size.
- Define `BatteryHealthResponse` with required non-null `batteries`, an array of `BatteryHealthBatteryResponse`. Define `BatteryHealthBatteryResponse` with all of `id`, `name`, `cellCount`, `capacity`, `cycles`, `status`, `pilots`, and `charges` required: `id` is `int64`, `cellCount` is positive `int32`, `capacity` is a positive decimal number, `cycles` is a nullable `int32` from `0` to `2147483647`, `status` is `BatteryStatus`, `pilots` is a non-null array of the existing `BatteryPilotResponse`, and `charges` is a non-null array of the existing `ChargeResponse`. Do not change the existing `ChargeResponse` or `BatteryPilotResponse` schemas.
- The response emits every declared property. An unknown `cycles` value is emitted as explicit JSON null. A charge without recorded resistance emits explicit JSON null for `cellResistances`, never an omitted property or an empty array. A battery with no charges emits an empty `charges` array. Recorded cell voltages and resistances keep their stored order and exact decimal values.
- Apply the battery name, status, cell count, capacity, and charge data rules to the read model only. Do not change battery creation, update, charge, retirement, association, import, export, backup, or flight behavior.
- Use these exact chart metrics for every battery `B` and charge `C`:
  - `averagePreChargeCellVoltage` is the arithmetic mean of `C.cellVoltages`.
  - `chargeLevelPercent` is `C.capacityCharged / B.capacity * 100`.
  - `voltageDifference` is `max(C.cellVoltages) - min(C.cellVoltages)`.
  - `cellVoltageDeviation[i]` is `C.cellVoltages[i] - averagePreChargeCellVoltage`.
  - `normalizedResistance` is `sum(C.cellResistances) * B.capacity / 1000 / B.cellCount` in `mΩ·Ah per cell`; use it only when `C.cellResistances` is present.
  - `resistanceImbalancePercent` is `(max(C.cellResistances) - min(C.cellResistances)) / mean(C.cellResistances) * 100`; use it only when `C.cellResistances` is present.
  - A linear trendline uses ordinary least squares on its series points. Draw a trendline only when the series has at least two points with at least two distinct x values. Otherwise omit that trendline instead of dividing by zero.
  - Box statistics use the sorted values and linear interpolation at index `(n - 1) * p` for `Q1` (`p = 0.25`), median (`p = 0.5`), and `Q3` (`p = 0.75`). Whiskers show the minimum and maximum values. A single value shows equal box and whisker positions.
  - Time axes use the `chargedAt` instant for ordering and spacing. Date labels use the UTC calendar date as `YYYY-MM-DD`. Charges without recorded resistance are skipped by resistance charts only and are never treated as zero. A chart with no values shows its own empty state. Chart scales handle one point and zero-width ranges without emitting NaN or Infinity coordinates.
- In the Battery workspace, add a keyboard-accessible view control with `List` and `Health` buttons, with `List` selected by default. The existing register table, pagination, and `Add battery` control stay unchanged in `List`. Selecting `Health` replaces the register table, pagination, and `Add battery` control with the read-only health view. Returning to `List` shows the existing register again. Opening `Health` or retrying starts a fresh `GET /api/battery-health` request. Ignore obsolete responses after leaving `Health` or after a newer retry.
- The health view has visible loading, error with retry, empty-data, and no-matching-battery states. An error must show the server failure and a retry control, not an empty or successful chart view. No create, edit, charge, retire, or association control appears in the health view for any role.
- Add these filters above the charts. Filter changes apply in the browser without a new request.
  - `Status` select: `Active` is the default; also offer `Retired` and `All statuses`.
  - `Cell count` select: `All cell counts` is the default; offer each distinct positive cell count in the loaded data, sorted ascending and shown as `2s`, `3s`, and so on.
  - `Minimum capacity (mAh)` and `Maximum capacity (mAh)` inputs: optional positive finite numbers in mAh. Both bounds are inclusive. A blank input is unbounded.
  - `Battery name` text input: trimmed, case-insensitive substring match. Blank matches every name.
  - Show a visible summary `Showing N of M batteries`.
  - Show field-level validation when a nonblank capacity is not a positive finite number or when the minimum is greater than the maximum. While the capacity range is invalid, show an accessible message and render no chart data instead of stale results. A `Reset filters` button restores the defaults above and clears filter errors.
- The selected battery set is the set of loaded batteries that matches every active filter. Use that set for every all-battery chart and for the single-battery selector. The single-battery selector lists matching batteries in `id` ascending order with visible labels that include the battery name, cell count, capacity, status, and associated pilot names, without internal identifiers. If two matching batteries still share the same complete visible label, disable those ambiguous options rather than exposing internal identifiers. Keep the selected battery while it still matches. If it stops matching, select the first matching battery. If no battery matches, disable the selector and show the no-matching-battery state. Selecting a battery updates the single-battery charts.
- Add these all-battery charts for the selected set, in these groups:
  - `Pre-charge voltage by charge level`: scatter of `(chargeLevelPercent, averagePreChargeCellVoltage)` per battery, one series per battery, with a per-battery linear trendline. Axes are charge level (`% of rated capacity`) and average pre-charge cell voltage (`V`).
  - `Overall pre-charge voltage trend`: the same scatter points, with one overall linear trendline across all plotted points in the selected set.
  - `Normalized resistance over time`: scatter of `(chargedAt, normalizedResistance)` per battery with a per-battery linear trendline. The y-axis is normalized resistance (`mΩ·Ah per cell`).
  - `Normalized resistance distribution`: one box plot per battery for its normalized resistance values.
  - `Cell voltage difference over time`: scatter of `(chargedAt, voltageDifference)` per battery with a per-battery linear trendline. The y-axis is `V`.
  - `Cell voltage difference distribution`: one box plot per battery for its voltage difference values.
  - `Resistance imbalance over time`: scatter of `(chargedAt, resistanceImbalancePercent)` per battery with a per-battery linear trendline. The y-axis is `%`. This graph is an additional health indicator beyond the notebooks; it highlights one cell degrading relative to the pack.
- Add these charts for the selected single battery:
  - `Per-cell resistance over time`: one series per cell with each cell's raw `cellResistances[cellIndex]` in `mΩ` over `chargedAt`, with a per-cell linear trendline. This matches the per-battery notebook view.
  - `Per-cell voltage deviation over time`: one series per cell with `cellVoltageDeviation` over `chargedAt`, with a per-cell linear trendline. This additional graph shows which cell is consistently weaker or higher than the pack average.
- Render charts with inline SVG and component-scoped styles. Do not add a chart library or any other dependency. Do not change shared global stylesheet rules. Each chart is a figure with an accessible caption and an SVG title and description. Each chart shows a visible text legend for its series and an accessible data table with the plotted values, which may sit in a collapsed details control. Do not rely on color alone to identify series. Label every filter, view button, and selector. Keep the view usable at a narrow mobile width without page-level horizontal overflow. Reuse existing application text colors and surfaces for all new text; do not add new text color values.
- Update `docs/SPEC.md`, `backend/SPEC.md`, and `frontend/SPEC.md` for the endpoint, the Battery workspace `List` and `Health` views, filter defaults and validation, metric definitions, chart list, roles, and accessibility expectations. Existing user guides and their captures describe the `List` flow and remain unchanged because `List` stays the default; `docs/architecture.md` and `README.md` do not enumerate this view and need no change.
- Regenerate and review the ignored `contracts/openapi.yaml` and the tracked `frontend/src/api/schema.d.ts`. Do not edit generated contracts by hand and do not commit `contracts/openapi.yaml`. Keep all new source code within the exact paths in the execution profile.
- Preserve behavior outside this scope, including the existing battery register and detail pages, battery create/edit/charge/retire operations, battery associations, battery import and export, backups, flights, and every existing API contract.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T34.md`
- `harness/tickets/done/Feature-T34.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/SPEC.md`
- `docs/SPEC.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `battery-health-api-contract`: add `backend/src/test/java/com/flightlog/backend/BatteryHealthApiTest.java`. Seed synthetic pilots, users for `ADMIN`, `PILOT`, and `VIEWER`, more than 100 batteries, and more than 100 charges so the complete inventory crosses the existing page size. Include active and retired batteries, a battery with no charges, unknown `cycles`, charges with null and recorded resistances, repeated charge instants, decimal values, and multiple associated pilots. Assert unauthenticated `GET /api/battery-health` returns `401` with the standard `ApiErrorResponse`. Assert every authenticated role returns `200` with `application/json` and the complete, untruncated inventory with the exact order rules, stored decimal values and cell order, sorted pilots, empty `charges` arrays, and explicit JSON null for unknown `cycles` and missing `cellResistances`. Confirm the response does not omit any declared property.
- `battery-health-openapi-contract`: in `BatteryHealthApiTest`, inspect `/v3/api-docs` and assert `GET /api/battery-health` has bearer security, a `200` response with `#/components/schemas/BatteryHealthResponse`, standard `400` and `401` error schemas, and no `403`. Assert exact property, required, and nullable sets for `BatteryHealthResponse` and `BatteryHealthBatteryResponse`, including non-null `batteries`, `pilots`, and `charges` arrays and nullable `cycles`. Update `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java` so its protected-operation inventory includes `GET /api/battery-health` and still expects no forbidden response. In `frontend/src/api/schema.test.ts`, validate the generated combined schemas with representative valid data, null `cycles` and `cellResistances`, rejected missing required properties, and rejected invalid values; assert the tracked TypeScript API types for the new schemas and operation. After `npm run api:types`, assert the tracked declaration matches a repeat generation.
- `battery-health-metrics-and-filters`: add `frontend/src/features/batteries/batteryHealth.test.ts`. Assert the exact average voltage, charge level, voltage difference, cell voltage deviation, normalized resistance, resistance imbalance, linear trend, box statistics, and chart-scale behavior from the scope, including single-point and equal-axis ranges, missing resistances, decimal values, and trendline omission cases. Assert the default `Active` status filter, exact cell count match, inclusive minimum and maximum capacity boundaries, trimmed case-insensitive name matching, combined filters, invalid range detection, and reset defaults.
- `battery-health-view-state`: add `frontend/src/features/batteries/BatteryHealthView.test.ts`. With controlled pending requests, assert the loading state, successful render, error alert with the server message and retry, retry starting a new request, ignore of an obsolete response after a retry, ignore of a response that completes after the view is closed, empty-data state, no-matching-filter state with its reset action, and that a failed request never renders as an empty or successful chart view.
- `battery-health-view-charts`: in `BatteryHealthView.test.ts`, render a synthetic dataset with active, retired, charge-less, resistance-less, and multi-cell batteries across several cell counts, capacities, and dates. Assert the default `Active` filter, `Showing N of M batteries`, cell count, capacity range, status, and name filter updates, invalid capacity errors with no chart series, reset behavior, single-battery selector context labels without internal identifiers, selection preservation and fallback, and disabled selection when no battery matches. Cover the selector before data is ready, no matching battery, two same-name batteries with distinct visible context, and two batteries with identical visible labels that become disabled ambiguous options. Assert every all-battery and single-battery chart appears with its exact title, accessible figure and SVG naming, visible series legend, and data table values. Assert scatter, trendline, and box geometry for known samples, omission of trendlines that lack two distinct x values, missing-resistance empty states, no NaN or Infinity coordinates, and no color-only series identification.
- `battery-health-list-toggle`: update `frontend/src/features/resources/ResourceListView.test.ts` and `frontend/src/services/flightlogApi.test.ts`. Compare the Batteries workspace with the current `List` baseline: the register, pagination, and `Add battery` behavior stay unchanged while only the new view control is added. Assert selecting `Health` calls the health endpoint once, renders the health view, hides the register, pagination, and `Add battery` control, and returning to `List` restores the register. Assert re-entering `Health` starts a fresh request and late responses after leaving do not change the current view. Assert other resource pages have no battery view toggle and keep their existing behavior. Assert `flightlogApi.batteries.health()` sends `GET /api/battery-health`. Assert a `VIEWER` can open the health view and sees no mutation controls, while the `List` view keeps its permitted admin and pilot controls.
- `battery-health-browser`: update `frontend/tools/browser-check.mjs`. Add a real-Chrome scenario using synthetic batteries with unique names and multiple cell counts, capacities, statuses, and charges with and without resistances. Open the Batteries workspace and select `Health` as each authenticated role. Assert `GET /api/battery-health` returns `200`, no mutation request occurs, default `Active` excludes retired batteries, cell count, capacity, and name filters update the visible legends and data tables, invalid capacity input shows the validation state, reset restores defaults, and the single-battery selector and per-cell charts update. Before selecting a battery from the asynchronously loaded selector, wait for the enabled control to contain exactly one option whose complete visible label matches the expected synthetic battery identity and context. If the expected option is missing, diagnose the actual `/api/battery-health` response instead of using a hidden value or delay. Assert chart SVG geometry and accessible data tables exist, charts have non-zero rendered size, and the view has no page-level horizontal overflow at desktop and mobile widths. Return to `List` and confirm the register still works. Keep existing browser scenarios and guide captures passing. Use hoisted helper declarations for any shared scenario helper and do not assert exact totals from shared fixtures.
- `battery-health-change-scope`: after implementation, run the tool-managed check and audit the complete changed-path list against `Execution profile.paths`. Confirm that prohibited dependency and shared stylesheet paths such as `frontend/package.json`, `frontend/package-lock.json`, `backend/build.gradle`, and `frontend/src/style.css` are outside the profile and rejected as changes, while every listed implementation path is accepted. Confirm no new external chart dependency or global stylesheet change exists and `contracts/openapi.yaml` stays uncommitted.
- `battery-health-documentation-review`: review `docs/SPEC.md`, `backend/SPEC.md`, and `frontend/SPEC.md` against the implementation. Confirm the endpoint, roles, ordering, null serialization, `List` and `Health` views, filter defaults and validation, metric definitions, chart list, accessibility rules, and preservation statements agree. Record the review evidence in the handoff.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Backend API annotation changes: from `backend/`, run `./gradlew generateOpenApi` and review the ignored `contracts/openapi.yaml`; from `frontend/`, run `npm run api:types`, inspect the tracked `frontend/src/api/schema.d.ts` diff, and confirm a repeat generation is clean. Generate the contract before frontend schema tests. Do not commit `contracts/openapi.yaml`.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes its dependency installation. On a macOS host, keep the host awake for the long browser check with a bounded helper such as `caffeinate`, and report any environment failure exactly without replacing the check with a narrower command.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="backend/SPEC.md docs/SPEC.md frontend/SPEC.md"` from the repository root, then run `git diff --check`.
- Do not add frontend or backend dependencies. Audit the final changed-path list and confirm only the declared implementation paths changed and no shared global stylesheet rule or unrelated behavior changed.

## One-time manual verification

None. Automated DOM, SVG geometry, accessibility, data-table, API, contract, and real-browser checks cover the visualizations and filters. No separate human-only visual review or retained screenshot is required.

## Acceptance criteria

1. `GET /api/battery-health` returns the complete, ordered, read-only battery and charge health inventory to every authenticated role, rejects unauthenticated callers, emits explicit nulls and empty arrays, and matches the generated OpenAPI and tracked frontend types. `battery-health-api-contract` and `battery-health-openapi-contract` verify this.
2. The Batteries workspace defaults to the unchanged `List` register and offers a read-only `Health` view for `ADMIN`, `PILOT`, and `VIEWER`, with fresh loads and correct loading, error, retry, empty, and no-match states. `battery-health-list-toggle`, `battery-health-view-state`, and `battery-health-browser` verify this.
3. Filters default to active batteries and narrow the selected set by cell count, inclusive capacity range, status, and name, with the `Showing N of M batteries` summary, validation, reset behavior, and single-battery selection rules. `battery-health-metrics-and-filters`, `battery-health-view-charts`, and `battery-health-browser` verify this.
4. All notebook-derived charts and the two additional graphs render with the exact metrics, trendline and box rules, missing-resistance handling, accessible names, legends, and data tables, without invalid geometry or color-only identification. `battery-health-metrics-and-filters`, `battery-health-view-charts`, and `battery-health-browser` verify this.
5. The three specifications match the implementation, no dependency or shared global style change is added, documentation formatting and whitespace checks pass, and behavior outside the declared scope remains unchanged. `battery-health-change-scope`, `battery-health-documentation-review`, and the standard project checks verify this.

## Optional: Specification changes

Update `docs/SPEC.md`, `backend/SPEC.md`, and `frontend/SPEC.md` for the battery health endpoint, Battery workspace `List` and `Health` views, filter defaults and validation, metric definitions, chart list, roles, and accessibility requirements. Keep existing battery, import, export, backup, and transfer rules consistent. Do not edit user guides or their captures.
