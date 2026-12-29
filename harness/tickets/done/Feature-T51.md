# Feature-T51. Add optional flight context fields

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/SPEC.md",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupDocument.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportFlightApplier.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportTransferValidator.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupRelatedRecordMapper.java",
    "backend/src/main/java/com/flightlog/backend/flight/Flight.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightContext.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightPurpose.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightRequest.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightResponse.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightService.java",
    "backend/src/main/resources/db/migration/V10__add_flight_context_fields.sql",
    "backend/src/test/java/com/flightlog/backend/BackupExportApiTest.java",
    "backend/src/test/java/com/flightlog/backend/BackupMergeApiTest.java",
    "backend/src/test/java/com/flightlog/backend/DatabaseMigrationTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightContextApiTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java",
    "backend/src/test/java/com/flightlog/backend/RegisterSortingApiTest.java",
    "docs/SPEC.md",
    "docs/user-guide-content/admin.md",
    "docs/user-guide-content/pilot.md",
    "frontend/SPEC.md",
    "frontend/src/api/schema.d.ts",
    "frontend/src/api/schema.test.ts",
    "frontend/src/features/resources/ResourceDetailView.vue",
    "frontend/src/features/resources/ResourceEditor.vue",
    "frontend/src/features/resources/flightContext.test.ts",
    "frontend/src/features/resources/flightCorrection.test.ts",
    "frontend/tools/browser-check.mjs"
  ],
  "checks": [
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
      "argv": ["npm", "run", "browser-check"]
    }
  ]
}
```

## Intent

A flight currently records only its pilot, model, airfield, batteries, takeoff time, duration, shared takeoff/landing count, optional event, and battery connection mode. Pilots cannot record why they flew, the weather or wind, the energy or fuel used, or how long the motor ran. Add these optional context fields to flight creation, correction, detail display, and the administrator JSON backup. Existing flights and older backups must keep working with null context values.

### Source

Source: reported missing features in the handoff from another session: "**Flight context fields.** No weather or wind, flight purpose (training, competition, test), energy or fuel used, or motor run time separate from total duration."; baseline revision `6d09660e905a7b8ef5aef7c168cf6adb6fb2e1d9` captured immediately before authoring this ticket.

## Scope and contract

- Add `FlightPurpose` in `backend/src/main/java/com/flightlog/backend/flight/FlightPurpose.java` with the exact enum values `TRAINING`, `COMPETITION`, `TEST`, and `OTHER`. The flight purpose is optional and nullable. The API and JSON use the enum names exactly. Put the shared context parsing, validation, and schema-shape helpers in `backend/src/main/java/com/flightlog/backend/flight/FlightContext.java`.
- Add these optional nullable flight fields. Every field is nullable in requests and required-but-nullable in `FlightResponse`; responses always emit every property, including explicit JSON null:
  - `purpose`: `FlightPurpose` or null.
  - `weather`: trimmed free text of at most 200 characters; blank becomes null.
  - `temperatureCelsius`: exact decimal JSON number from -100 through 100 inclusive; numeric strings, booleans, and other non-number values are rejected.
  - `windSpeedKmh`: exact decimal nonnegative JSON number with no maximum; numeric strings and other non-number values are rejected.
  - `windGustKmh`: exact decimal nonnegative JSON number with no maximum; numeric strings and other non-number values are rejected.
  - `windDirectionDegrees`: whole integer from 0 through 359 inclusive.
  - `energyUsedWh`: exact decimal strictly positive JSON number with no maximum; numeric strings and other non-number values are rejected.
  - `fuelUsedMl`: exact decimal strictly positive JSON number with no maximum; numeric strings and other non-number values are rejected.
  - `motorRunTimeSeconds`: whole integer from 1 through 2,147,483,647 inclusive. When both `motorRunTimeSeconds` and `durationSeconds` are present, `motorRunTimeSeconds` must not be greater than `durationSeconds`. Exact decimal values keep their numeric value and scale through storage and reads. A create request that omits a field or sends null stores null. A correction (`PUT /api/flights/{id}`) replaces all context fields: omission or null clears the stored value, and a valid value replaces it. Invalid input returns `400` with the standard `ApiErrorResponse` and field errors, changes no flight, and records no audit entry.
- Keep all existing flight create, correction, overlap, airfield visibility, pilot-management, battery, response, and audit behavior unchanged. A successful create still records `FLIGHT_RECORDED`; a successful correction still records `FLIGHT_CORRECTED`. The new fields create no extra audit action. `ADMIN` and a `PILOT` who currently manages the flight's actual pilot keep the existing create and correction access; `VIEWER` remains forbidden.
- Generated OpenAPI must expose the fields exactly: `FlightRequest` properties are optional and nullable (`type` with both the value type and `"null"`), while `FlightResponse` lists every new property in `required` and allows null. The descriptions must state the units, bounds, exact decimal behavior, trim behavior, null/clear semantics, and the `motorRunTimeSeconds <= durationSeconds` rule. `FlightPurpose` must generate as a string enum with the four names plus the nullable request/response forms. Set the numeric formats to `int32` for `windDirectionDegrees` and `motorRunTimeSeconds`, and leave the decimal properties as `number` with the stated minimums and maximums. Regenerate the ignored `contracts/openapi.yaml` for review only and regenerate the tracked `frontend/src/api/schema.d.ts`; do not hand-edit generated files. Confirm a repeat `npm run api:types` run leaves the tracked declaration unchanged.
- Extend the version-1 JSON backup's flight record with the same context properties as required properties on export, using the existing `FlightDetails` unwrapped object and explicit nulls. Older version-1 backups that omit the new properties are accepted and treated as null, matching the existing omission behavior for `event` and `batteryConnectionMode`. Backup Merge and Replace apply the same validation and storage rules as the API; invalid values return the standard `400` backup failure and leave existing rows unchanged. Backup export and import must round-trip every context value.
- Do not change the flight-history CSV/XLSX transfer schema. The existing 15-column and prior 14-column formats, flight import, flight export, and their limits stay unchanged; new context fields are carried by the API and the complete JSON backup only.
- Add the context fields to the flight creation form, the **Edit flight** dialog, and the flight detail grid for eligible callers. Use visible labels `Purpose`, `Weather`, `Temperature (°C)`, `Wind speed (km/h)`, `Wind gust (km/h)`, `Wind direction (°)`, `Energy used (Wh)`, `Fuel used (ml)`, and `Motor run time (seconds)`. Use a `Purpose` select with `Not recorded`, `Training`, `Competition`, `Test`, and `Other`. Use text or numeric inputs for the remaining optional fields; blank means null and clear on correction. The detail grid places the nine cells after the existing `Event` cell in this order: `Purpose`, `Weather`, `Temperature`, `Wind speed`, `Wind gust`, `Wind direction`, `Energy used`, `Fuel used`, `Motor run time`. Show `—` for null. Format values with the field unit, and show `Motor run time` with the existing `formatDuration` presentation; a stored value of zero is invalid and cannot appear.
- Update `docs/SPEC.md`, `backend/SPEC.md`, and `frontend/SPEC.md` so all flight field lists, validation rules, backup rules, and UI statements agree. In `docs/user-guide-content/admin.md`, update the flight creation instructions to also describe the optional context fields, and update the sentence `Update the takeoff time, duration, shared takeoff-and-landing count, or event, then select **Save changes**.` so the guide also mentions the new optional context fields. In `docs/user-guide-content/pilot.md`, update the sentences `Enter the takeoff time, duration, and optional event, then save.` and `correct its takeoff time, duration, shared takeoff/landing count, or event.` the same way. Keep all other guide text and capture definitions unchanged.
- No weather service call, attachments, flying-day grouping, flight deletion, or flight-copy behavior is part of this ticket. Do not change the `Flight` table's existing columns, IDs, transfer keys, or relationships.
- Prerequisites: None.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T51.md`
- `harness/tickets/done/Feature-T51.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/SPEC.md`
- `docs/SPEC.md`
- `docs/user-guide-content/admin.md`
- `docs/user-guide-content/pilot.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`

The backend and frontend source/test paths are covered by the built-in `backend/src/` and `frontend/src/` allowances. The listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `flight-context-api` in `backend/src/test/java/com/flightlog/backend/FlightContextApiTest.java`: create flights with every context field, read them back, correct and clear each field, and assert explicit nulls in every `FlightResponse`. Assert rejected values for out-of-range temperature, negative wind speed or gust, zero or negative energy or fuel, out-of-range wind direction, non-integer motor run time, `motorRunTimeSeconds` greater than `durationSeconds`, invalid purpose, and numeric strings for decimal fields; assert the status is `400`, no row changes, no audit entry is added, and a valid flight in the same test remains intact. Assert `ADMIN` and a current manager of the actual pilot can create and correct, an unmanaged `PILOT` gets `403`, a `VIEWER` gets `403`, and an unauthenticated caller gets `401`. Assert `FLIGHT_RECORDED` and `FLIGHT_CORRECTED` still record one audit entry per successful mutation.
- `flight-context-openapi` in `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java`: update the exact `FlightRequest` and `FlightResponse` property sets to include every new field, add the new fields to the nullable-field table, and assert every `FlightResponse` property is required and nullable while every `FlightRequest` property is optional and nullable. Assert the generated types and limits for `purpose`, `temperatureCelsius`, `windSpeedKmh`, `windGustKmh`, `windDirectionDegrees`, `energyUsedWh`, `fuelUsedMl`, and `motorRunTimeSeconds`. Also update `backend/src/test/java/com/flightlog/backend/RegisterSortingApiTest.java` so its exact `FLIGHT_PROPERTIES` field set includes the nine new context fields. That set drives both the `FlightResponse` component schema property and required assertions and the paginated flight row field set. Keep `RegisterSortingApiTest`'s route, query-parameter, sort, and other contract assertions unchanged. Keep `FlightLogApiIntegrationTest`'s route inventory and other contract assertions unchanged.
- `flight-context-backup` in `backend/src/test/java/com/flightlog/backend/BackupExportApiTest.java` and `BackupMergeApiTest.java`: update the exact flight field set to include the context properties and assert explicit nulls on export. Add round-trip cases that preserve non-null context values through Merge and Replace, clear values on explicit null, accept an older version-1 flight record that omits all new properties, reject an invalid context value with `400` and no writes, and keep unrelated flights, comments, and audits unchanged. Keep the existing backup field-set assertions for all other collections unchanged.
- `flight-context-migration` in `backend/src/test/java/com/flightlog/backend/DatabaseMigrationTest.java`: update the latest main migration version to `10` and both migration-executed counts to `9`. The pre-migration fixture must include a representative flight; after all migrations, assert that flight's existing values, relationships, comments, and audit entries are preserved and every new flight context column is nullable with null values for that existing row. Keep the existing Hibernate missing-column control passing.
- `flight-context-frontend` in `frontend/src/features/resources/flightContext.test.ts`: mount the flight creation form and the **Edit flight** dialog, assert every new label and control appears, and assert the submitted `FlightRequest` carries each populated value and null for blank fields. Assert that a failed save keeps the draft values and shows the server error; a successful correction refreshes the displayed detail cells. Mount the flight detail view and assert all nine detail cells render the stored values with the stated units and `—` for null. Keep the existing non-context form, battery, overlap, and focus assertions passing. Also update the existing exact correction-request assertion in `frontend/src/features/resources/flightCorrection.test.ts` so it expects the nine new context fields as null for blank values, and keep its other existing assertions passing. Update `frontend/src/api/schema.test.ts` to match the generated `FlightRequest` and `FlightResponse` property types and nullability exactly; a repeat `npm run api:types` must leave the tracked schema unchanged.
- `flight-context-browser` in `frontend/tools/browser-check.mjs`: add the `flight-context-admin` scenario. It creates a synthetic flight with purpose, weather, temperature, wind speed, wind gust, wind direction, energy used, fuel used, and motor run time, asserts exactly one `POST /api/flights` with the submitted values, and asserts the saved detail shows every value. It then corrects one context value and clears another, asserts exactly one `PUT /api/flights/{id}` and the refreshed detail, and checks a `motorRunTimeSeconds` value greater than the duration is rejected without changing the saved flight. Keep every existing flight scenario passing and make no external weather request.
- `flight-context-documentation-review`: update the three specification files and the two guide sentences described in Scope and contract. Search `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `docs/user-guide-content/admin.md`, and `docs/user-guide-content/pilot.md` for stale flight field lists and contradictory context statements; record the exact search commands and results in the handoff. If another tracked file has a stale flight field list, record it as follow-up work instead of editing it.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Backend API annotation changes and generated contract: from `backend/`, run `./gradlew generateOpenApi` and review the ignored `contracts/openapi.yaml`; do not commit it. Run this before the frontend tests because `frontend/src/api/schema.test.ts` reads that generated contract. From `frontend/`, run `npm run api:types`, review the tracked `frontend/src/api/schema.d.ts` diff, and confirm a repeat run leaves it unchanged.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- Profile checks: the execution profile lists `./gradlew generateOpenApi`, `npm run api:types`, and `npm run browser-check`; the runner adds the automatic backend test/Checkstyle and frontend typecheck/test/build checks. Confirm every changed path stays inside the execution profile paths.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`. The Evaluator reruns read-only Prettier check mode with `frontend/node_modules/.bin/prettier --check <exact Markdown paths>` from the repository root; the tool-managed runner's `format-markdown` log provides the write-mode evidence.

## One-time manual verification

None. Backend API tests, backup tests, migration tests, frontend component tests, and the real-browser scenario verify the fields, validation, storage, backup, and display.

## Acceptance criteria

1. `FlightRequest`, `FlightResponse`, and the backup flight record expose the nine optional context fields with the stated validation, exact decimal preservation, enum values, trim behavior, and null/clear semantics; invalid input returns `400` atomically and unchanged flight or audit data. `flight-context-api` verifies this.
2. Generated OpenAPI and `frontend/src/api/schema.d.ts` contain the exact request optional/nullable and response required/nullable shapes, limits, and descriptions; repeat generation is unchanged. `flight-context-openapi` and the updated `frontend/src/api/schema.test.ts` verify this.
3. Backup Merge and Replace round-trip all context values, accept older backups that omit them, reject invalid values without writes, and preserve unrelated records; the 15/14-column flight-history transfer schema stays unchanged. `flight-context-backup` verifies this.
4. Migration `V10__add_flight_context_fields.sql` adds only nullable columns, preserves every existing flight value and relationship, and updates the migration test version and executed count. `flight-context-migration` verifies this.
5. The flight creation form, edit dialog, and detail view display and edit the fields with the stated labels, units, and `—` null state; failed saves retain the draft and show errors; the browser scenario passes. `flight-context-frontend` and `flight-context-browser` verify this.
6. The three specification files and the two guide files are consistent, the Markdown checks pass, and no unrelated behavior changed. `flight-context-documentation-review` and the Markdown checks verify this.

## Optional: Specification changes

`docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `docs/user-guide-content/admin.md`, and `docs/user-guide-content/pilot.md` may change only for the flight context fields, their validation and display, backup compatibility, and the edited guide sentences described in Scope and contract. Keep all other statements consistent and do not change flight-history transfer formats, authorization rules, permissions, or unrelated product behavior.
