# Feature-T19. Record a shared takeoff and landing count per flight

## Intent

Let users record how many takeoff-and-landing cycles a completed flight contains, with one shared count defaulting to 1.

## Scope and contract

- There are no prerequisites. Add one positive integer field, `takeoffLandingCount`, to each flight. It represents the same number of takeoffs and landings; it is not two independently editable counts. A flight is logged only after it has landed. A crash or other special landing remains described by the existing flight comment/event; do not add a separate crash or landing-type field.
- `POST /api/flights` and `PUT /api/flights/{id}` accept an optional nullable `takeoffLandingCount`; omission or `null` defaults to `1`, and a supplied value must be an integer from 1 through 2,147,483,647. Invalid supplied values return `400` without writes. Persist the count as non-null. Every flight response includes the required non-null count. Existing authorization, correction identity, and audit rules remain unchanged.
- The flight recorder starts at `1`; its accessible positive-integer control uses one shared takeoff/landing label. The correction editor loads and saves the persisted count. Flight list, dashboard, detail, and related-flight views display it as both the number of takeoffs and landings. Preserve the user's valid draft after server errors.
- Flight-history CSV/XLSX exports add `takeoffLandingCount` immediately after `durationSeconds`; the CSV value is decimal integer text and the XLSX value is a numeric cell. The new ordered schema has 15 columns. Continue accepting the prior 14-column schema, defaulting its rows to `1`; an empty count cell in the new schema also defaults to `1`. Reject supplied fractional, zero, negative, or out-of-range values with `400` and no partial changes.
- Version-1 JSON backup exports always include `takeoffLandingCount` in each flight. Keep `formatVersion: 1`; imports of earlier version-1 snapshots that omit the field, or provide it as `null`, default to `1`. Legacy six-array seed/backup JSON and dev seeds likewise default a missing or `null` count to `1`. Exports and imports preserve explicit values, count-only changes are real corrections, and replacement restores the count exactly. Flight-transfer and backup previews include the count in no-op/change comparisons and affected-state binding.
- The database is freshly created at startup, so no migration or historical-data backfill is required. The current dev fixture omits the field and must continue to load each flight with count `1`.
- Update `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `backend/DEV-GUIDELINES.md`, `README.md`, and the ADMIN/PILOT/VIEWER user guides with the field, default, validation, UI display, and transfer compatibility rules. Regenerate and review OpenAPI and tracked frontend API types; do not hand-edit or commit the ignored generated OpenAPI file.
- Do not add or change same-model overlap enforcement here; that behavior is specified separately in [Feature-T18](../Feature-T18.md).

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths:

- `harness/plan.md`
- `harness/tickets/Feature-T19.md`
- `harness/tickets/done/Feature-T19.md`

Additional Orchestrator-closeout-only paths: None.

Additional implementation paths:

- `docs/SPEC.md`
- `backend/SPEC.md`
- `frontend/SPEC.md`
- `backend/DEV-GUIDELINES.md`
- `README.md`
- `docs/user-guide-content/admin.md`
- `docs/user-guide-content/pilot.md`
- `docs/user-guide-content/viewer.md`
- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`

## Mechanical checks (the Evaluator re-runs)

- `flight-count-api-contract`: extend `FlightLogApiIntegrationTest` to create and correct counts of `1` and greater values; assert omitted and `null` requests default to `1`, invalid supplied values return `400` without writes or audit changes, and mutation responses plus later GET/list reads return the persisted value. Extend `frontend/src/api/schema.test.ts` to assert the request property's optional/nullable/default shape and the response property's required, non-null positive-integer schema.
- `flight-count-ui`: extend `modelTypeAndImage.test.ts` and `flightCorrection.test.ts` to verify the recorder default, shared accessible label, whole-positive-number validation, correction initialization/submission, visible count in list/detail/dashboard/related flights, and retained drafts after errors. Extend the actual browser check to record and correct a count greater than one and verify the refreshed UI.
- `flight-count-csv-xlsx`: extend `FlightExportApiTest` and `FlightImportApiTest` to assert the exact 15-column order, numeric XLSX cell type, export/import round trip for multiple counts, count-only updates reported and audited as updates, 14-column legacy import defaulting to 1, and an empty count cell in the new schema defaulting to 1. Invalid numeric cells/values fail without partial changes.
- `flight-count-json-backup`: extend `BackupExportApiTest` and `BackupMergeApiTest` to assert new version-1 exports include the required field and that both Merge and Replace preserve explicit counts; earlier version-1 snapshots missing/null counts default to 1. Extend `LegacyBackupImportApiTest` to assert older six-array JSON remains valid and defaults counts to 1.
- `flight-count-seed-compatibility`: extend `DevSeedProfileTest` to assert the existing bundled fixture, which omits the field, starts successfully and exposes count `1`; a synthetic seed can set a larger count and returns that exact value through the public API.
- From `backend/`, run `./gradlew test`, `./gradlew checkstyleMain`, and `./gradlew generateOpenApi`, then review the ignored OpenAPI output. From `frontend/`, run `npm run api:types` and review tracked declarations, `npm run typecheck`, `npm test`, `npm run build`, and the configured root browser journey.
- Format the exact changed Markdown paths and run `git diff --check`.

## One-time manual verification

None; the public API, transfer, seed, and actual-browser scenarios above cover the behavior.

## Acceptance criteria (the Evaluator judges)

1. A completed flight stores and returns one shared positive integer takeoff/landing count; omitted or null input defaults to `1`, and invalid supplied values have no side effects. The API and generated-schema assertions pass.
2. The recorder, correction editor, lists, dashboard, and details display and preserve the count, with an accessible shared label and a default of `1`. The named frontend and browser checks pass.
3. CSV/XLSX, version-1 backups, legacy seed/backup JSON, and dev seeds preserve explicit counts and apply the documented `1` default to older or unspecified inputs without breaking prior formats. The named transfer, backup, and seed regressions pass.
4. Product/API specifications, developer guidance, README, and all role guides consistently document the shared count and compatibility behavior; all applicable standard checks pass.

## Optional: Specification changes

Update `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `backend/DEV-GUIDELINES.md`, `README.md`, and `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md`. Confirm the field, defaults, validation, UI display, and old-format compatibility agree.
