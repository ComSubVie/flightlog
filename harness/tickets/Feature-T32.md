# Feature-T32. Export battery data as JSON, SQLite, CSV, and XLSX

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "README.md",
    "backend/DEV-GUIDELINES.md",
    "backend/SPEC.md",
    "backend/build.gradle",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryExportController.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryExportExceptionHandler.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryRepository.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryTransferDocument.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryTransferExportQuery.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryTransferJsonWriter.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryTransferService.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryTransferSqliteWriter.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryTransferTabularWriter.java",
    "backend/src/main/java/com/flightlog/backend/battery/ChargeRepository.java",
    "backend/src/test/java/com/flightlog/backend/BatteryExportApiTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java",
    "backend/src/test/java/com/flightlog/backend/OpenApiResponseRequirednessTest.java",
    "docs/SPEC.md",
    "docs/user-guide-content/admin.md",
    "docs/user-guide-content/pilot.md",
    "docs/user-guide-content/viewer.md",
    "frontend/SPEC.md",
    "frontend/src/api/schema.d.ts",
    "frontend/src/api/schema.test.ts",
    "frontend/src/api/types.ts",
    "frontend/src/features/dataTransfer/DataTransferView.test.ts",
    "frontend/src/features/dataTransfer/DataTransferView.vue",
    "frontend/src/services/flightlogApi.test.ts",
    "frontend/src/services/flightlogApi.ts",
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
        "FILES=README.md backend/DEV-GUIDELINES.md backend/SPEC.md docs/SPEC.md docs/user-guide-content/admin.md docs/user-guide-content/pilot.md docs/user-guide-content/viewer.md frontend/SPEC.md"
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

Pilots and administrators need to export their battery inventory and complete charge history for backup, migration, analysis, and hand-off. Add a complete battery export from the Data transfer view and API in four formats: JSON and SQLite for lossless structured data, and flattened CSV and XLSX for spreadsheets.

## Scope and contract

- Prerequisite: Feature-T31 (batteries may belong to multiple pilots) must be accepted first. Export uses each battery's complete sorted `pilotKeys` association list.
- Add authenticated `GET /api/battery-transfers/export` with required query parameter `format=json|sqlite|csv|xlsx` and optional `bom` boolean defaulting to `false`. `bom=true` is valid only for `csv`; any other combination returns `400`. Invalid or missing `format` returns `400`. Any authenticated `ADMIN`, `PILOT`, or `VIEWER` caller may export; unauthenticated callers remain `401`.
- Export includes every battery and every charge with its ordered cell voltages and nullable ordered cell resistances across all pages, including retired batteries. There are no export filters and no pagination truncation. Public IDs, internal versions, credentials, and unknown unrelated fields are not emitted.
- Export supports `Accept` negotiation for the selected format's media type: `application/json` for JSON, `application/vnd.sqlite3` for SQLite, `text/csv; charset=UTF-8` for CSV, and `application/vnd.openxmlformats-officedocument.spreadsheetml.sheet` for XLSX. An absent or blank `Accept` header is accepted; an otherwise-valid authenticated request whose `Accept` does not accept the selected representation receives a bodyless `406` without generating or returning a file. Authentication and parsing failures keep their JSON error contract.
- Every successful export returns the selected media type, exact `Content-Length`, `Cache-Control: no-store`, and `Content-Disposition: attachment` with `battery-data.json`, `battery-data.sqlite`, `battery-data.csv`, or `battery-data.xlsx`. Errors use the standard API error shape (`400`, `401`, `406` where applicable).
- JSON export is a UTF-8 object with required properties `formatVersion` (`1`), `batteries`, and `charges`. Each battery record has `key`, `pilotKeys`, `name`, `cellCount`, `capacity`, `cRating`, `chargeCRating`, `maxDischargeCRating`, `manufacturer`, `batteryType`, `weightGrams`, `cycles`, `purchaseDate`, and `status`; nullable values are emitted explicitly as JSON null. `pilotKeys` is a sorted array of stable pilot keys. Each charge record has `key`, `batteryKey`, `chargedAt` (UTC ISO-8601 instant), `capacityCharged`, `cellVoltages`, and `cellResistances` (null when not recorded). Batteries and charges are ordered deterministically by stable key ascending. The export limit is 64 MiB inclusive; exceeding the limit fails explicitly with no partial file.
- SQLite export creates a valid single-file SQLite database. It contains `battery_transfer_meta` with one row (`format_version` = `1`), `batteries` with columns `key`, `name`, `cell_count`, `capacity`, `c_rating`, `charge_c_rating`, `max_discharge_c_rating`, `manufacturer`, `battery_type`, `weight_grams`, `cycles`, `purchase_date`, `status`; `battery_pilots` with `battery_key` and `pilot_key`; and `charges` with `key`, `battery_key`, `charged_at`, `capacity_charged`, `cell_voltages`, and `cell_resistances`. Decimal values are stored as exact text, `cell_voltages` and nullable `cell_resistances` are JSON array text, and keys match the stable transfer keys and foreign-key relationships. The file limit is 64 MiB inclusive and failure returns no partial file.
- CSV and XLSX are flattened exports with the same ordered 19 columns: `batteryKey`, `pilotKeys`, `batteryName`, `cellCount`, `capacity`, `cRating`, `chargeCRating`, `maxDischargeCRating`, `manufacturer`, `batteryType`, `weightGrams`, `cycles`, `purchaseDate`, `status`, `chargeKey`, `chargedAt`, `capacityCharged`, `cellVoltages`, `cellResistances`. Emit one row per charge with battery columns repeated, and one row for a battery with no charges with all charge columns blank. Order rows by battery key ascending, then charge key ascending. `pilotKeys`, `cellVoltages`, and `cellResistances` are JSON array text; blank means unknown, null, or absent. CSV is UTF-8 with the requested optional leading BOM, RFC 4180-style quoting for Unicode and multiline data, and the same reversible formula-prefix protection used by flight export. XLSX is a valid macro-free Office Open XML workbook with a `Battery data` worksheet, text cells for keys, arrays, dates, status, manufacturer, and type, numeric cells for numeric battery/charge values, and no formulas. Both formats enforce inclusive limits of 64 MiB file size, 128 MiB expanded workbook content, 256 ZIP entries, and 1,048,576 worksheet rows including the header, failing explicitly instead of truncating.
- Add a `Battery transfers` section to `/data-transfer` visible to every authenticated role. It contains a readable heading, an export format selector with SQLite (default), JSON, CSV, and XLSX options, a CSV-only `Include UTF-8 BOM` checkbox defaulting off, and an `Export batteries` button. No battery filter or pagination controls are sent. Show pending, success (`Saved <filename>`), and accessible error states without blocking navigation; unmounting or navigating away while a request is pending must not create a stale download or success message.
- Add one SQLite JDBC dependency to `backend/build.gradle` for the backend SQLite export (for example `org.xerial:sqlite-jdbc` with a stable Java 25-compatible version). Do not add frontend dependencies; use standard browser download APIs. Do not change existing flight transfer, backup, or unrelated API behavior.
- Update `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `README.md`, `backend/DEV-GUIDELINES.md`, and all three role guides with the new endpoint, media types, formats, limits, and UI behavior. Regenerate and review ignored `contracts/openapi.yaml` and tracked `frontend/src/api/schema.d.ts`; do not edit generated contracts by hand.
- Prerequisites: Feature-T31.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T32.md`
- `harness/tickets/done/Feature-T32.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `README.md`
- `backend/DEV-GUIDELINES.md`
- `backend/SPEC.md`
- `backend/build.gradle`
- `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java`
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

- `battery-export-structured`: add `backend/src/test/java/com/flightlog/backend/BatteryExportApiTest.java`. Create multiple batteries, including shared multi-pilot batteries, retired batteries, batteries with no charges, and batteries with many charges across more than one page; include nullable metadata, decimals, Unicode, and cell resistances. Export JSON and SQLite as each authenticated role and independently parse both outputs. Assert exact `formatVersion` and SQLite meta version, complete battery and charge inventories with exact stable keys, sorted `pilotKeys`, fields and decimal values, ordering, null preservation, and no internal IDs or versions. Assert an empty dataset still produces valid empty JSON/SQLite files and that later-page records are included. Assert 64 MiB limit inclusive boundary and explicit failure without partial output when exceeded.
- `battery-export-tabular`: in the same test class, export CSV and XLSX with batteries that have zero, one, and multiple charges. Independently parse CSV and the `Battery data` worksheet and assert the exact ordered 19 headers, repeated battery fields, one blank-charge row per charge-less battery, row ordering, JSON array cells, blank nullable cells, Unicode/multiline/quote handling, reversible formula-prefix protection, and exact BOM and non-BOM outputs. Inspect XLSX ZIP content types, relationships, worksheet, and cell types independently of the exporter; assert numeric and text cells are as specified and formula-like strings are not formulas. Assert each inclusive format limit and explicit failure when exceeded.
- `battery-export-http-contract`: in the same test class, assert `ADMIN`, `PILOT`, and `VIEWER` can export and unauthenticated callers get `401`. Assert missing/invalid `format` and `bom` outside CSV return `400` with the standard API error shape. Exercise the selected-format `Accept` negotiation with absent, exact, wildcard, quality-zero, parameter-constrained, and malformed headers; assert bodyless `406` for unacceptable otherwise-valid requests and `200` with the selected media type otherwise. Assert `Content-Disposition` filenames, `Cache-Control: no-store`, and Content-Length for all four formats. Assert OpenAPI documents the operation, required `format`, optional `bom`, explicit parameter locations/requiredness/formats, and binary/text response media types; assert tracked `frontend/src/api/schema.d.ts` contains matching types and remains stable after a repeat `npm run api:types`. Update `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java` so its complete-inventory transfer-path and protected-operation OpenAPI expectations include the new authenticated `GET /api/battery-transfers/export` operation.
- `battery-export-ui`: update `frontend/src/features/dataTransfer/DataTransferView.test.ts`, `frontend/src/services/flightlogApi.test.ts`, and `frontend/src/api/schema.test.ts`. Assert every authenticated role sees the `Battery transfers` export controls, the format selector includes SQLite (default), JSON, CSV, and XLSX, the BOM checkbox appears only for CSV and defaults off, clicking `Export batteries` calls the export client with the selected format and BOM and no filters, the browser download starts, `Saved <filename>` appears, accessible errors appear without a download, duplicate requests are prevented, and a pending response after unmount or route navigation does not create a stale download or success message.
- `battery-export-browser`: update `frontend/tools/browser-check.mjs` and `frontend/tools/user-guide.node-test.mjs`. In real Chrome, use the isolated synthetic setup to export and save JSON, SQLite, CSV, and XLSX as applicable roles; validate saved bytes independently (parse JSON and SQLite/CSV/XLSX structure, verify complete synthetic battery and charge expectations, filenames, and no filter parameters), verify the CSV BOM toggle appears only for CSV, and verify pending-navigation and error behavior. Keep existing flight export/import, backup, guide-capture, focus, and layout scenarios passing; do not change capture names, routes, roles, or privacy scopes.
- `battery-export-documentation-review`: review `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `README.md`, `backend/DEV-GUIDELINES.md`, and the three role guides against the implementation. Confirm the four formats, media types, flattening rules, limits, role visibility, and UI controls are documented consistently and no unrelated transfer contract is described incorrectly. Record the review evidence in the handoff.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Dependency change: update `backend/build.gradle` with the single SQLite JDBC dependency and verify the resolved dependency graph adds no unrelated runtime library beyond its declared transitive dependencies; report the exact dependency coordinates and version. Do not add frontend dependencies.
- Backend API annotation changes: from `backend/`, run `./gradlew generateOpenApi` and review the ignored `contracts/openapi.yaml`; from `frontend/`, run `npm run api:types`, inspect the tracked `frontend/src/api/schema.d.ts` diff, and confirm a repeat generation is clean. Do not commit `contracts/openapi.yaml`.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The configured browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes its dependency installation. On a macOS host, keep the host awake for the long browser check with a bounded helper such as `caffeinate`, and report any environment failure exactly without replacing the check with a narrower command.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`.
- Audit the final changed-path list. Only the declared implementation paths may change. Confirm no import endpoint, flight transfer, backup, or unrelated behavior changed.

## One-time manual verification

None. Backend format tests, HTTP contract tests, component tests, and the configured real-browser download check cover the export formats, limits, role visibility, and UI behavior. If Excel/LibreOffice is unavailable, rely on independent ZIP/XML and SQLite/JSON inspection; report any environment failure rather than bypassing the UI.

## Acceptance criteria

1. Authenticated readers can export complete battery data in valid JSON, SQLite, flattened CSV, and flattened XLSX using the documented schemas, ordering, media types, headers, and limits. `battery-export-structured`, `battery-export-tabular`, and `battery-export-http-contract` verify this.
2. The `/data-transfer` `Battery transfers` controls are visible to every authenticated role, offer the four formats with CSV-only BOM defaulting off, start real downloads, and handle pending, success, error, duplicate, and stale-navigation cases. `battery-export-ui` and `battery-export-browser` verify this.
3. OpenAPI and tracked frontend types describe the export contract, only the authorized SQLite dependency is added, specifications and guides agree, and unresolved failures are not masked. `battery-export-http-contract`, `battery-export-documentation-review`, and the standard project checks verify this.
4. Behavior outside the declared battery-export scope, including flight transfers, backup, and existing battery APIs, remains unchanged.

## Optional: Specification changes

Update `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `README.md`, `backend/DEV-GUIDELINES.md`, and `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md` for the battery export contract. Keep existing flight transfer, backup, and battery rules consistent.
