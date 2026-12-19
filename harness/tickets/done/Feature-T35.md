# Feature-T35. Calculate battery health scores and show them in the battery list

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/DEV-GUIDELINES.md",
    "backend/SPEC.md",
    "backend/src/main/java/com/flightlog/backend/battery/Battery.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryHealthBackfill.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryHealthCalculator.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryHealthPolicy.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryHealthRecalculator.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryHealthStatus.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryHealthSummaryResponse.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryHealthTrend.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryImportService.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryResponse.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryService.java",
    "backend/src/main/java/com/flightlog/backend/battery/Charge.java",
    "backend/src/main/java/com/flightlog/backend/battery/ChargeResponse.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportDocumentApplier.java",
    "backend/src/main/resources/db/migration/V7__add_battery_health.sql",
    "backend/src/test/java/com/flightlog/backend/BatteryHealthApiTest.java",
    "backend/src/test/java/com/flightlog/backend/BatteryHealthScoreApiTest.java",
    "backend/src/test/java/com/flightlog/backend/BatteryImportApiTest.java",
    "backend/src/test/java/com/flightlog/backend/BatteryPilotAssociationMigrationApiTest.java",
    "backend/src/test/java/com/flightlog/backend/BackupMergeApiTest.java",
    "backend/src/test/java/com/flightlog/backend/DatabaseMigrationTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java",
    "backend/src/test/java/com/flightlog/backend/battery/BatteryHealthCalculatorTest.java",
    "docs/SPEC.md",
    "docs/user-guide-content/admin.md",
    "docs/user-guide-content/pilot.md",
    "docs/user-guide-content/viewer.md",
    "frontend/SPEC.md",
    "frontend/src/api/schema.d.ts",
    "frontend/src/api/schema.test.ts",
    "frontend/src/api/types.ts",
    "frontend/src/features/batteries/BatteryHealthChart.vue",
    "frontend/src/features/batteries/BatteryHealthView.test.ts",
    "frontend/src/features/batteries/BatteryHealthView.vue",
    "frontend/src/features/batteries/batteryHealth.test.ts",
    "frontend/src/features/batteries/batteryHealth.ts",
    "frontend/src/features/flights/flightRules.test.ts",
    "frontend/src/features/resources/ResourceListView.test.ts",
    "frontend/src/features/resources/ResourceListView.vue",
    "frontend/src/features/resources/modelTypeAndImage.test.ts",
    "frontend/tools/browser-check.mjs",
    "frontend/tools/user-guide.node-test.mjs"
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
        "FILES=backend/DEV-GUIDELINES.md backend/SPEC.md docs/SPEC.md docs/user-guide-content/admin.md docs/user-guide-content/pilot.md docs/user-guide-content/viewer.md frontend/SPEC.md"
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

Users cannot see a current battery health value in the Batteries list. They also cannot tell whether a battery is improving or declining without opening its charge history or the Feature-T34 charts. Battery health must be calculated from the existing battery and charge data, updated whenever a charge changes the history, and calculated for legacy and imported records that do not have a stored value. The Batteries list must show the current score, status, and trend. The stored per-charge score must also feed a health score trend chart in the Feature-T34 `Health` view.

The calculation process must be easy to update later. Put all tunable values and the algorithm version in one policy class, put the formula and process in one pure calculator class, and store the algorithm version with each calculated score so a formula change can recalculate old data without a new database migration.

## Scope and contract

- Prerequisite: Feature-T34 must be accepted first. This ticket extends its Battery Health view with a health score trend chart and changes the charge response data that both tickets use. Do not change the Feature-T34 filter behavior, existing charts, or endpoint path.
- Add migration `backend/src/main/resources/db/migration/V7__add_battery_health.sql` with nullable columns `charges.health_score` and `charges.health_algorithm_version`, and nullable columns `batteries.health_score`, `batteries.health_status`, `batteries.health_trend`, and `batteries.health_algorithm_version`. A stored score is an integer from `0` to `100`. Stored status values are `GOOD`, `FAIR`, `POOR`, or `UNKNOWN`; stored trend values are `IMPROVING`, `STABLE`, `DECLINING`, or `UNKNOWN`. Do not put derived health fields in any backup or battery transfer schema.
- Add `BatteryHealthStatus` (`GOOD`, `FAIR`, `POOR`, `UNKNOWN`) and `BatteryHealthTrend` (`IMPROVING`, `STABLE`, `DECLINING`, `UNKNOWN`) enums. Add `BatteryHealthSummaryResponse` with required non-null `status` and `trend` and required nullable integer `score` from `0` to `100`.
- Add `health` as a required non-null property of `BatteryResponse`. It contains the battery's current `BatteryHealthSummaryResponse`. A battery with no usable charge has `score: null`, `status: UNKNOWN`, and `trend: UNKNOWN`. A battery with one scored charge has its score and status and `trend: UNKNOWN`. A battery with two or more scored charges has its current trend. Every response that returns `BatteryResponse` includes `health`.
- Add `healthScore` as a required nullable integer property of `ChargeResponse` from `0` to `100`. After a charge is calculated it is present and non-null. It is `null` only when a stored charge has no calculated score yet, such as before backfill or after direct test data insertion. Emit explicit null; never omit the property.
- Keep transfer and backup contracts unchanged. Do not add health fields to the version-1 JSON backup, complete backup, battery JSON/SQLite/CSV/XLSX export, battery import input, or legacy converter. Import and restore calculate health from their applied battery and charge data. Exported data remains identical to the Feature-T32 and Feature-T33 contracts.
- Put every tunable value and the algorithm version in `BatteryHealthPolicy`: version `1`, empty cell voltage `3.50 V`, full cell voltage `4.20 V`, minimum expected charge percent `10`, voltage spread limit `0.05 V`, resistance imbalance limit `50%`, weights `0.40` capacity health, `0.20` cell voltage balance, `0.20` resistance imbalance, and `0.20` resistance growth, `GOOD` minimum `85`, `FAIR` minimum `65`, and trend delta `3`. The calculator accepts a policy instance. Changing the policy or calculator must not require changes to entities, repositories, controllers, import services, backup code, or Vue components.
- Put the whole formula and process in one pure `BatteryHealthCalculator` with no persistence code. The process evaluates a battery's charges in chronological order with `chargedAt` ascending and `id` ascending as a tie-break. Use these exact rules for each charge:
  - `averagePreChargeCellVoltage` is the arithmetic mean of `cellVoltages`.
  - `chargeLevelPercent` is `capacityCharged / battery.capacity * 100`.
  - `expectedChargePercent` is `clamp((FULL_CELL_VOLTAGE - averagePreChargeCellVoltage) / (FULL_CELL_VOLTAGE - EMPTY_CELL_VOLTAGE) * 100, 0, 100)`.
  - When `expectedChargePercent >= 10`, `capacityHealthScore` is `clamp(chargeLevelPercent / expectedChargePercent * 100, 0, 100)` and becomes the battery's latest capacity score. When it is below `10`, use the battery's previous capacity health score when one exists; otherwise omit this component.
  - `voltageDifference` is `max(cellVoltages) - min(cellVoltages)`. `cellVoltageBalanceScore` is `clamp(100 * (1 - voltageDifference / 0.05), 0, 100)`.
  - When the charge has `cellResistances`, calculate `meanCellResistance`, `resistanceImbalancePercent = (max - min) / mean * 100`, `resistanceImbalanceScore = clamp(100 * (1 - resistanceImbalancePercent / 50), 0, 100)`, and `resistanceGrowthScore = clamp(100 * baselineMeanCellResistance / meanCellResistance, 0, 100)`. The baseline is the mean cell resistance of the battery's earliest charge with resistances. Keep the latest resistance imbalance and growth scores for later charges without resistance; a later charge with resistance updates them. If the battery has no resistance readings yet, omit both resistance components.
  - Calculate the weighted average over the available components with weights from `BatteryHealthPolicy`. Renormalize the weights when a component is missing. Round half up to an integer and clamp the result from `0` to `100`.
  - A battery with no scored charge has no score. Its status is `UNKNOWN`, and its trend is `UNKNOWN`. Otherwise the battery score is the latest charge score. Status is `GOOD` for `85` to `100`, `FAIR` for `65` to `84`, and `POOR` for `0` to `64`. Trend compares the latest score with the previous scored charge: `IMPROVING` when the change is at least `+3`, `DECLINING` when it is at least `-3`, and `STABLE` otherwise. With fewer than two scored charges, trend is `UNKNOWN`.
- Add `BatteryHealthRecalculator` to persist calculator output. Give each stored charge score the current algorithm version. Give each battery summary the current score, status, trend, and algorithm version. A battery with no charges gets null score, `UNKNOWN` status, `UNKNOWN` trend, and the current algorithm version. The recalculator must load the complete history for a battery, including all pages and ordered cell voltages and resistances, and must save all affected rows in the current transaction.
- Recalculate health in these paths:
  - Recording a new charge through `POST /api/batteries/{id}/charges`: recalculate the complete charge history for that battery, including earlier missing scores and any backdated charge's effect on later scores, then update the battery summary.
  - Updating a battery's capacity through `PUT /api/batteries/{id}`: recalculate the battery's history because capacity health uses the rated capacity. Other battery edits leave the current values unchanged.
  - Battery import commit: recalculate affected batteries after all imported batteries and charges are applied, inside the same transaction. Preview performs no calculations or writes.
  - Backup merge and replace: recalculate affected batteries after all imported batteries and charges are applied, inside the same transaction.
  - Legacy and missing data: add `BatteryHealthBackfill` as an idempotent startup runner. Recalculate every battery that has a missing or outdated battery summary or any charge with a missing or outdated score or algorithm version. The backfill runs after database migrations. Recalculation must use the current policy and update stored versions.
- Product-owner decision (2026-12-19, run `Feature-T35-20261219-1850`, `human-acceptance-2.md`): the owner chose option A, "Accept the narrower startup rule", with the disposition "Decisions given, continue". For the startup `BatteryHealthBackfill` requirement above, the startup backfill keeps the V7 legacy-marker and stored-health metadata scope and does not recalculate fully untouched batteries and charges created after V7; align `backend/SPEC.md`, `backend/DEV-GUIDELINES.md`, and tests with that rule.
- Changing the formula or process must be confined to `BatteryHealthPolicy` and `BatteryHealthCalculator`: edit the values or process, increment the policy version, and let `BatteryHealthBackfill` recalculate records whose stored version is outdated on the next startup. Do not duplicate the formula in SQL migrations, entities, services, importers, backup code, or frontend code.
- Show battery health in the Batteries register. Add a `HEALTH` column after `LIFETIME CYCLES` and before `STATUS`. Keep every existing column and order otherwise unchanged. Show `Unknown` when `health.status` is `UNKNOWN` or `health.score` is null. Otherwise show `{Status} · {score} · {Trend}`, for example `Good · 86 · Stable`. Use `Trend unknown` when the trend is `UNKNOWN`. Status and trend must be visible text, not color alone. The text must be readable for `ADMIN`, `PILOT`, and `VIEWER`.
- Extend the Feature-T34 Health view with a `Health score over time` chart. For the selected battery set, plot each charge with a non-null `healthScore` as `(chargedAt, healthScore)` with one series per battery and the existing scatter plus per-battery trendline pattern. In the single-battery section, show the selected battery's score history in the same way. Skip null scores in the chart and its data table. Keep the existing chart captions, accessible figure and SVG naming, legends, data tables, no-NaN scaling, and filter behavior.
- Update `docs/SPEC.md`, `backend/SPEC.md`, `backend/DEV-GUIDELINES.md`, and `frontend/SPEC.md` for the health formula, status and trend rules, storage, recalculation triggers, policy/version update procedure, API response fields, list column, and score trend chart. Add a short battery health explanation to `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md`. Keep existing guide capture names and routes unchanged.
- Regenerate and review the ignored `contracts/openapi.yaml` and tracked `frontend/src/api/schema.d.ts`. Do not edit generated contracts by hand and do not commit `contracts/openapi.yaml`. Do not add any dependency.
- Preserve all existing battery, charge, flight, import, export, backup, association, comment, and audit behavior outside the declared health additions.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T35.md`
- `harness/tickets/done/Feature-T35.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/DEV-GUIDELINES.md`
- `backend/SPEC.md`
- `docs/SPEC.md`
- `docs/user-guide-content/admin.md`
- `docs/user-guide-content/pilot.md`
- `docs/user-guide-content/viewer.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `battery-health-policy-and-calculator`: add `backend/src/test/java/com/flightlog/backend/battery/BatteryHealthCalculatorTest.java`. Test the exact formulas and example outcomes from the scope, including `3.50 V` with `50%` charged producing capacity score `50`, the `10%` expected-charge boundary and carry-forward behavior, missing resistance carry-forward, earliest resistance baseline, missing-component weight renormalization, rounding half up, clamping, status boundaries at `65` and `85`, trend boundaries at `-3`, `+3`, and missing scores. Instantiate the calculator with a custom `BatteryHealthPolicy` and prove weights, voltages, thresholds, and bands change without changing the calculator or persistence. Assert the current policy version.
- `battery-health-score-recalculation`: add `backend/src/test/java/com/flightlog/backend/BatteryHealthScoreApiTest.java`. Through the public API and repositories, assert that a battery with no charges returns `score: null`, `status: UNKNOWN`, and `trend: UNKNOWN`; a new charge stores its score and algorithm version and updates the battery summary; a second charge updates the trend; a backdated charge recalculates the ordered history and trend; a charge with no resistance carries forward earlier resistance data; a low-voltage charge that adds only half the rated capacity produces a `FAIR` or `POOR` result and not `GOOD`; and a capacity edit recalculates stored scores. Assert every `ADMIN`, `PILOT`, and `VIEWER` battery list read returns the same health values. Insert legacy rows with null scores and an older algorithm version, run the backfill twice, and assert the first run calculates current scores and versions for all affected charges and batteries, the second run changes nothing, and an outdated version triggers recalculation.
- `battery-health-score-contract`: in `BatteryHealthScoreApiTest`, inspect `/v3/api-docs` and assert `BatteryResponse.health` is required and non-null with `BatteryHealthSummaryResponse` as its schema; assert `BatteryHealthSummaryResponse` has exactly required `score`, `status`, and `trend`, with nullable integer `score` from `0` to `100` and exact status and trend enum values. Assert `ChargeResponse.healthScore` is required, nullable, integer, and `0` to `100`. Assert serialized responses include explicit null `health.score` and explicit null `healthScore` and omit no declared property. Update `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java` exact `BatteryResponse` and `ChargeResponse` property and required sets and nullable assertions. Update `backend/src/test/java/com/flightlog/backend/BatteryHealthApiTest.java` for the added `ChargeResponse.healthScore` schema field. In `frontend/src/api/schema.test.ts`, validate the generated combined schemas for valid and invalid health values, null score and healthScore, missing required properties, and exact schema property sets; assert the tracked TypeScript types for `BatteryHealthSummaryResponse`, `BatteryHealthStatus`, `BatteryHealthTrend`, `BatteryResponse.health`, and `ChargeResponse.healthScore`; assert a repeat `npm run api:types` is clean.
- `battery-health-import-backup-migration`: update `backend/src/test/java/com/flightlog/backend/BatteryImportApiTest.java`, `backend/src/test/java/com/flightlog/backend/BackupMergeApiTest.java`, `backend/src/test/java/com/flightlog/backend/BatteryPilotAssociationMigrationApiTest.java`, and `backend/src/test/java/com/flightlog/backend/DatabaseMigrationTest.java`. Assert battery import creates and updates charge scores and battery summaries in the same transaction and leaves preview without writes. Assert backup merge and replace calculate health for restored batteries and charges. Assert the pre-V6 legacy database test observes calculated health after startup migration and backfill. Update migration version and count assertions to `7` and the new total, and assert the new nullable columns exist and older values and relationships are preserved. Assert battery export JSON/SQLite/CSV/XLSX and backup documents still contain no derived health fields.
- `battery-health-list-ui`: update `frontend/src/features/resources/ResourceListView.test.ts` and the typed `BatteryResponse` fixtures in `frontend/src/features/flights/flightRules.test.ts` and `frontend/src/features/resources/modelTypeAndImage.test.ts`. Assert the Batteries register has the `HEALTH` header in the required position, keeps all existing headers and values, and displays exact text for `Good · 86 · Stable`, `Fair · 65 · Declining`, `Poor · 0 · Improving`, `Good · 90 · Trend unknown`, and `Unknown`. Assert the text is present for every role, no other resource register gains the column, and existing battery register behavior stays unchanged.
- `battery-health-score-trend-ui`: update `frontend/src/features/batteries/batteryHealth.test.ts`, `frontend/src/features/batteries/BatteryHealthView.test.ts`, `frontend/src/features/batteries/BatteryHealthView.vue`, `frontend/src/features/batteries/batteryHealth.ts`, and `frontend/src/features/batteries/BatteryHealthChart.vue`. Assert the new `Health score over time` chart maps non-null `healthScore` values by `chargedAt` for each selected battery and for the selected single battery, skips null scores without treating them as zero, draws trendlines only when the series qualifies, exposes its caption, accessible naming, legend, and data table, and updates with filters. Keep all Feature-T34 chart, filter, selection, accessibility, and no-NaN tests passing.
- `battery-health-score-browser`: update `frontend/tools/browser-check.mjs` and `frontend/tools/user-guide.node-test.mjs` if guide assertions need updates. In real Chrome, use synthetic batteries with unique names and charges. Open the Batteries register as each authenticated role and assert the `Health` column shows `Unknown` before the first charge, shows the score and status with `Trend unknown` after one charge, and updates the score and trend after a second charge. Assert the Feature-T34 `Health` view shows the `Health score over time` chart and its data table for the selected synthetic battery, and assert a null score is skipped. Keep existing battery and guide captures, routes, roles, and browser scenarios passing. Use hoisted helper declarations and do not assert exact totals from shared fixtures.
- `battery-health-documentation-review`: review `docs/SPEC.md`, `backend/SPEC.md`, `backend/DEV-GUIDELINES.md`, `frontend/SPEC.md`, and the three user guides against the implementation. Confirm the formula, policy and version update procedure, recalculation triggers, API fields, list display, score trend chart, and unchanged transfer and backup contracts agree. Confirm no formula logic is duplicated outside `BatteryHealthPolicy` and `BatteryHealthCalculator`. Record the review evidence in the handoff.
- `battery-health-change-scope`: audit the final changed-path list against `Execution profile.paths`. Confirm every listed path is used and no dependency manifest, lockfile, shared global stylesheet, backup or transfer schema, or unrelated path changed. Confirm `contracts/openapi.yaml` remains uncommitted and no formula constants or weights were copied into another layer.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Backend API annotation changes: from `backend/`, run `./gradlew generateOpenApi` and review the ignored `contracts/openapi.yaml`; from `frontend/`, run `npm run api:types`, inspect the tracked `frontend/src/api/schema.d.ts` diff, and confirm a repeat generation is clean. Generate the contract before frontend schema tests. Do not commit `contracts/openapi.yaml`.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes its dependency installation. On a macOS host, keep the host awake for the long browser check with a bounded helper such as `caffeinate`, and report any environment failure exactly without replacing the check with a narrower command.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="backend/DEV-GUIDELINES.md backend/SPEC.md docs/SPEC.md docs/user-guide-content/admin.md docs/user-guide-content/pilot.md docs/user-guide-content/viewer.md frontend/SPEC.md"` from the repository root, then run `git diff --check`.
- Do not add dependencies. Audit the final changed-path list and confirm only the declared implementation paths changed and no unrelated behavior changed.

## One-time manual verification

None. Automated calculator, API, migration, import, backup, schema, component, and real-browser checks cover the health calculation, list display, trend chart, legacy backfill, and import paths.

## Acceptance criteria

1. Every authenticated role sees a stored `health` summary and score, status, and trend in the batteries list, with `Unknown` before usable charge data and visible text for status and trend. `battery-health-list-ui`, `battery-health-score-recalculation`, and `battery-health-score-browser` verify this.
2. The calculator follows the agreed capacity, voltage balance, resistance imbalance, resistance growth, weighting, status, trend, rounding, and missing-data rules, and all tunable values and the algorithm version live in one policy class with one pure calculator. `battery-health-policy-and-calculator` and `battery-health-documentation-review` verify this.
3. Adding a charge, changing capacity, importing battery data, restoring a backup, or starting with legacy or missing health values recalculates the complete ordered history and persists current scores and versions inside the transaction. `battery-health-score-recalculation` and `battery-health-import-backup-migration` verify this.
4. OpenAPI, tracked frontend types, and response serialization expose the required health summary and nullable charge score with exact requiredness and enum values. `battery-health-score-contract` verifies this.
5. The Feature-T34 Health view shows a `Health score over time` chart from stored per-charge scores, skips null scores, and preserves all existing charts and filters. `battery-health-score-trend-ui` and `battery-health-score-browser` verify this.
6. Documentation and guides agree on the score, status, trend, recalculation process, and how to change the formula; backup, export, import, and unrelated behavior remain unchanged. `battery-health-change-scope`, `battery-health-documentation-review`, and the standard project checks verify this.

## Optional: Specification changes

Update `docs/SPEC.md`, `backend/SPEC.md`, `backend/DEV-GUIDELINES.md`, `frontend/SPEC.md`, and the three user guide content files for the battery health formula, status and trend values, storage, recalculation triggers, formula update procedure, API fields, list column, and score trend chart. Keep existing battery transfer, backup, flight, and UI rules consistent.
