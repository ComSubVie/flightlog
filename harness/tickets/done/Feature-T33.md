# Feature-T33. Import battery data from JSON and SQLite and convert legacy battery logs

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
    "backend/src/main/java/com/flightlog/backend/battery/Battery.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryImportController.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryImportCounts.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryImportJsonReader.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryImportParser.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryImportPlan.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryImportPlanner.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryImportPreviewQuery.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryImportPreviewResponse.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryImportRequest.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryImportResponse.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryImportService.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryImportSqliteReader.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryImportStateHasher.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryImportTokenBinding.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryRepository.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryTransferDocument.java",
    "backend/src/main/java/com/flightlog/backend/battery/Charge.java",
    "backend/src/main/java/com/flightlog/backend/battery/ChargeRepository.java",
    "backend/src/test/java/com/flightlog/backend/BatteryImportApiTest.java",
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
    "frontend/tools/user-guide.node-test.mjs",
    "harness/gates/CommitScopeTest.java",
    "harness/gates/commit-scope.java",
    "tools/README.md",
    "tools/battery_log_convert.py",
    "tools/test_battery_log_convert.py"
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
      "argv": ["python3", "tools/test_battery_log_convert.py"]
    },
    {
      "cwd": ".",
      "argv": ["java", "harness/gates/commit-scope.java", "--self-test"]
    },
    {
      "cwd": ".",
      "argv": ["java", "harness/gates/preflight.java", "--self-test"]
    },
    {
      "cwd": ".",
      "argv": [
        "make",
        "-o",
        "install",
        "format-markdown",
        "FILES=README.md backend/DEV-GUIDELINES.md backend/SPEC.md docs/SPEC.md docs/user-guide-content/admin.md docs/user-guide-content/pilot.md docs/user-guide-content/viewer.md frontend/SPEC.md tools/README.md"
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

Administrators and pilot managers need to restore or merge battery metadata, charge history, and resistance readings from the structured files exported by Feature-T32, and the owner needs a one-time way to convert the legacy `../batterylog/batteries.db` SQLite database into the new format. Add a merge-only preview/commit import for JSON and SQLite plus a standard-library Python conversion CLI for the legacy database.

## Scope and contract

- Prerequisites: Feature-T31 (multi-pilot batteries) and Feature-T32 (export schemas, JSON/SQLite document shape, and SQLite JDBC dependency) must be accepted first.
- Legacy feasibility evidence (read-only, sanitized): `../batterylog/batteries.db` has SHA-256 `eaa501b3ce7d14f13bf4b2791f9fd59c0f37b45de8a9e51ef7a415e855295652` and tables `batteries` (45 rows), `charges` (232 rows), and `resistance` (285 rows). It has no pilot ownership, uses `battery_id` as the unique legacy identity, uses `name` as a non-unique product name, uses `-1` for unknown `charge_cycles` and `max_discharge_rate`, uses `1900-01-01` for unknown `date_added`, uses `in_use = 0` for 3 retired batteries, stores charge voltages with `NULL` for unused cells, stores resistance values with `0` for unused cells, and has 74 resistance rows with no same-date charge row. Do not copy private legacy values into ticket, test, or documentation output.
- Legacy converter decision: add `tools/battery_log_convert.py` using only the Python standard library (`sqlite3`, `json`, `uuid`, `datetime`, `argparse`, `pathlib`, `tempfile`, `os`). It accepts `--input <legacy.db>` and `--output <new.json>`, reads the legacy `batteries`, `charges`, and `resistance` tables, and writes an atomic new-format JSON file with `formatVersion: 1`, `batteries`, and `charges` matching the Feature-T32 schema. It never contacts FlightLog, never applies changes, never reads unrelated files, and never writes input values into diagnostics. It fails without a partial output file when the input is missing, corrupt, or structurally unsupported.
- Legacy converter mapping: generate a new UUID transfer key for each battery and charge; set battery `pilotKeys` to `[]`; map battery `name` to the legacy `battery_id`, followed by a single space and the legacy `name` when that legacy name is nonblank; map `cellCount` from `cells`, `capacity` from `capacity`, `cRating` from `discharge_rate`, `maxDischargeCRating` from positive `max_discharge_rate` values and null for `-1`/`0`; map `chargeCRating`, `weightGrams` to null; trim blank `manufacturer`/`battery_type` to null; map `cycles` from nonnegative `charge_cycles` and null for `-1`; map `purchaseDate` from `date_added` except `1900-01-01` to null; map `status` to `RETIRED` when `in_use = 0`, otherwise `ACTIVE`. For each `charges` row, map `chargedAt` to the legacy `date` at UTC midnight (`YYYY-MM-DDT00:00:00Z`), `capacityCharged` from `charge`, and `cellVoltages` from the first `cells` `begin_voltage_cellN` values in cell order. Attach a same-date `resistance` row as `cellResistances` using the first `cells` values; use null when no same-date resistance exists. Ignore resistance rows that have no same-date charge row and report only their count in the footer summary. Reject any used-cell or capacity value that is invalid for the new schema rather than silently dropping it.
- CLI tests in `tools/test_battery_log_convert.py` use synthetic SQLite fixtures only. Cover sentinel mapping, battery `battery_id` + legacy `name` combination, retired status, same-date resistance attachment, 0 unused resistance cells, ignored unmatched resistance rows with count, exact new JSON document shape and new keys, atomic output on failure, and sanitized diagnostics that do not echo private input values. Keep test output and temporary files outside tracked paths.
- Add authenticated `POST /api/battery-transfers/preview` and `POST /api/battery-transfers/import` accepting multipart `file`, required query parameter `format=json|sqlite`, repeated query parameter `defaultPilotIds` (required, nonempty unique positive integer pilot IDs), optional raw JSON multipart part `assignments` whose object maps a battery stable key from the file to a nonempty unique array of positive integer pilot IDs that overrides `defaultPilotIds` for that battery, and for import a required `previewToken` query parameter from the matching preview. Roles are `ADMIN` and `PILOT`; `VIEWER` and unauthenticated callers are rejected with the standard `403`/`401` contract.
- Preview is read-only. It parses the exact Feature-T32 JSON schema (`formatVersion: 1`, `batteries`, `charges`, rejecting unknown properties and malformed values) or the exact Feature-T32 SQLite schema (`battery_transfer_meta` version 1 and exact `batteries`, `battery_pilots`, `charges` tables and columns). Battery and charge keys must be nonblank unique strings of at most 80 characters. Every charge `batteryKey` must resolve to a battery in the same file. Validate battery fields with the existing battery request constraints, validate positive charge capacity and voltages, require voltage count equal to the battery cell count, and validate optional resistances as either absent or positive for every cell. Reject malformed, unsupported, or conflicting data with `400` and no writes.
- Preview returns `previewToken`, exact `counts` with `batteries` and `charges` `create`, `update`, and `noOp` counts, and a `batteries` array containing each incoming battery's `key`, `name`, action (`create`, `update`, or `noOp`), and current `existingPilots` summaries (`id`, `name`) for an existing matched battery, sorted by pilot ID. The UI uses those existing associations to show the user which pilots are already associated before adding or changing a pilot. Preview reads and reports all pages and performs no writes, audit events, or token side effects.
- Compact file limits: JSON file 64 MiB inclusive; SQLite file 64 MiB inclusive; reject larger files before parsing with `400`. Validate all keys, structure, and values before planning.
- Merge is the only import mode. Commit revalidates authorization, file, format, default pilot IDs, assignments, and current affected state inside one transaction and verifies the preview token before any write; any stale file, input, identity, or state mismatch returns `409` with no writes. Invalid schema/values return `400`, unauthorized roles, selected pilots, or existing battery associations return `403`, and unauthenticated callers return `401`.
- For every incoming battery matched by stable key, update its metadata fields, preserve its public ID and transfer key, preserve any existing associated pilots, and add the selected pilot set (the per-battery assignment when present, otherwise `defaultPilotIds`). Associations are only added, never removed; duplicate additions are idempotent. For a new battery, create it with the incoming key and the selected pilot set; at least one selected pilot is required for every new battery. Existing batteries absent from the file keep their metadata, associations, and charges unchanged.
- For every incoming charge matched by stable key, update its battery link and values; for a new charge, create it with the incoming key; existing charges absent from the file remain unchanged. Charges never increment or recalculate the battery lifetime `cycles` value; the incoming battery `cycles` field is the authoritative value. Cell voltages and resistances must match the target battery cell count after the battery merge. Preserve matching public battery/charge IDs and unrelated histories. Record actor-attributed local audit evidence for actual battery or charge creation/update operations; no-op operations create no audit evidence. Do not delete batteries, charges, flights, comments, or audit entries.
- Authorization: `ADMIN` may import for any selected pilot and any existing battery. A `PILOT` must currently manage every pilot ID in `defaultPilotIds`, every pilot ID in every per-battery assignment, and every pilot currently associated with every existing battery matched by the file. Reject an unauthorized selection or existing association with `403` and no writes. The preview must not leak unmanaged pilot identities or file values to unauthorized callers.
- Preview token binding must include the authenticated actor, exact file bytes, format, complete `defaultPilotIds` set, complete per-battery assignment map, and relevant current battery, charge, and association state. Changing any bound input or state invalidates the previous preview with `409`; repeated commit with the same token and unchanged state must not duplicate data.
- Add an accessible `Import batteries` flow on `/data-transfer` for `ADMIN` and `PILOT`, hidden from `VIEWER`. The flow offers JSON/SQLite format selection, a file input, and a default pilot selector that loads every pilot page (or provides accessible search/pagination) and only offers enabled, unambiguous, writable pilot choices. After preview, show exact battery/charge create/update/no-op counts and each incoming battery's name, action, and current associated pilot names; allow an optional per-battery pilot override selector that uses the same all-page/writable/no-ambiguity rules. Default selections apply to all batteries; a per-battery override replaces the default selection for that battery, and selected pilots are added to existing associations. Keep choices after errors, prevent duplicate requests, invalidate the preview on file, format, default-pilot, or override changes and identity or route changes, ignore stale responses after navigation or reselection, restore focus to `Import batteries` after keyboard Cancel or successful commit, and make Cancel start no request after reads settle. A successful commit reports authoritative counts and restored focus.
- `VIEWER` sees no battery import controls and direct calls remain forbidden. Keep existing flight transfer, backup, export, and battery management UI behavior unchanged.
- Add an exact gate extension to `harness/gates/commit-scope.java` adding only `tools/battery_log_convert.py` and `tools/test_battery_log_convert.py` to the declarable exact-path allowlist. `harness/gates/CommitScopeTest.java` must prove each new exact path is accepted only when declared, its undeclared form is rejected, a neighboring path such as `tools/battery_log_convert_extra.py` remains rejected, and existing gate behavior and self-tests remain unchanged.
- Update `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `README.md`, `backend/DEV-GUIDELINES.md`, `tools/README.md`, and all three role guides with the import contract, pilot assignment and add-only semantics, legacy converter mapping, and CLI usage. Regenerate and review ignored `contracts/openapi.yaml` and tracked `frontend/src/api/schema.d.ts`; do not edit generated contracts by hand.
- Prerequisites: Feature-T31 and Feature-T32.

### Ticket-assigned gate extensions

- `tools/battery_log_convert.py`
- `tools/test_battery_log_convert.py`

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T33.md`
- `harness/tickets/done/Feature-T33.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `README.md`
- `backend/DEV-GUIDELINES.md`
- `backend/SPEC.md`
- `docs/SPEC.md`
- `docs/user-guide-content/admin.md`
- `docs/user-guide-content/pilot.md`
- `docs/user-guide-content/viewer.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`
- `harness/gates/CommitScopeTest.java`
- `tools/README.md`

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `battery-import-json-sqlite`: add `backend/src/test/java/com/flightlog/backend/BatteryImportApiTest.java`. Use synthetic JSON and SQLite files matching the Feature-T32 schemas. As `ADMIN` and a managing `PILOT`, preview and import create/update/no-op inventories, multiple pilots per battery, batteries with no charges, charges with and without resistances, decimal values, Unicode, and later-page-sized datasets. Assert exact counts, complete response fields, preserved public IDs/transfer keys, preserved absent batteries/charges, `pilotKeys` syntax validation independent of ownership, and that charges never modify lifetime cycle totals. Assert malformed JSON/SQLite schemas, unknown properties/tables, duplicate keys, unresolved charge battery keys, wrong cell counts, invalid resistances, and oversized files return `400` with no writes.
- `battery-import-merge`: in the same test class, assert merge matches batteries and charges by stable key, creates missing records, updates matched records, leaves no-op records unchanged, and never deletes records. Assert every incoming battery gets the default pilot set when no per-battery override exists, gets the override set instead when one exists, and preserves existing associations while adding selected pilots; repeated additions are idempotent. Assert new batteries require a nonempty selected pilot set, existing pilot associations are never removed by import, and existing unchanged associations remain. Verify actor-attributed audit entries only for actual creates/updates.
- `battery-import-authorization-api`: in the same test class, assert unauthenticated callers get `401`, `VIEWER` gets `403`, and an authorized `PILOT` succeeds only when managing every selected pilot and every pilot currently associated with each matched battery; test an unmanaged default pilot, an unmanaged per-battery override pilot, an existing battery with an unmanaged association, and an `ADMIN` success. Assert no writes, audit entries, or association changes on every denial. Verify preview does not disclose unmanaged pilot identities or file values.
- `battery-import-token-staleness`: in the same test class, assert the preview token binds actor, exact file bytes, format, default pilot set, complete per-battery assignment map, and affected state. Change each input independently (file, format, default pilots, one override, authenticated identity) and change current battery/charge/association state; assert `409` and no writes for each mismatch. Assert an unchanged repeat commit is rejected without duplicate writes; assert atomic failure leaves complete existing state unchanged.
- `battery-import-contract`: assert generated OpenAPI and tracked `frontend/src/api/schema.d.ts` document the preview/import operations, multipart `file` and optional `assignments` parts, `format`, `defaultPilotIds`, and `previewToken` parameter names/locations/requiredness/formats, preview and response schemas, and documented error statuses. Assert `frontend/src/api/schema.test.ts` validates the generated request/response shapes and a repeat `npm run api:types` is clean. Update `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java` so its complete-inventory transfer-path and protected-operation OpenAPI expectations include the new authenticated `POST /api/battery-transfers/preview` and `POST /api/battery-transfers/import` operations and their documented 403 responses.
- `battery-import-ui`: update `frontend/src/features/dataTransfer/DataTransferView.test.ts`, `frontend/src/services/flightlogApi.test.ts`, and `frontend/src/api/schema.test.ts`. Assert `ADMIN` and `PILOT` see `Import batteries`, `VIEWER` does not; JSON/SQLite format selection; all pilot pages load with enabled unambiguous writable options only; default and per-battery override choices apply and reset as specified; preview displays exact counts, battery actions, and existing associated pilot names; file/format/default/override/identity/route changes invalidate previews; errors retain choices; duplicate requests are prevented; stale responses after navigation or reselection are ignored; actual keyboard Cancel starts no request after reads settle and restores focus; successful commit shows authoritative counts and restores focus. Assert no existing flight/backup controls regress.
- `battery-import-browser`: update `frontend/tools/browser-check.mjs` and `frontend/tools/user-guide.node-test.mjs`. In real Chrome with the isolated synthetic setup, exercise an `ADMIN` and a managing `PILOT` importing a synthetic new-format file through the UI, including default and per-battery pilot overrides, existing association visibility, preview invalidation, keyboard Cancel/focus, error retention, and successful authoritative counts; verify a `VIEWER` sees no import controls. Keep all existing flight transfer, backup, export, guide-capture, focus, and layout scenarios passing; do not change capture names, routes, roles, or privacy scopes.
- `battery-legacy-cli`: run `python3 tools/test_battery_log_convert.py`. Use synthetic legacy SQLite fixtures only; assert the exact mapping in the scope contract, generated new keys, empty `pilotKeys`, same-date resistance attachment, ignored unmatched resistance rows with reported count, retired and unknown sentinel handling, exact new JSON schema, atomic failure/no partial output for corrupt or unsupported inputs, sanitized diagnostics without private values, and CLI `--help` documenting input/output usage. Do not read or assert private values from `../batterylog/batteries.db` in tests.
- `battery-import-gate-extension`: `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test` prove the exact new declarations, undeclared rejection, neighboring-path rejection, and preservation of existing gate behavior. Verify `tools/README.md` describes the new CLI and its usage matches the implementation.
- `battery-import-documentation-review`: review `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `README.md`, `backend/DEV-GUIDELINES.md`, `tools/README.md`, and the three role guides against the implementation. Confirm merge-only import, add-only pilot assignment, preview/commit staleness, role visibility, file limits, and legacy mapping are documented consistently and no private legacy values appear. Record the review evidence in the handoff.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Backend API annotation changes: from `backend/`, run `./gradlew generateOpenApi` and review the ignored `contracts/openapi.yaml`; from `frontend/`, run `npm run api:types`, inspect the tracked `frontend/src/api/schema.d.ts` diff, and confirm a repeat generation is clean. Do not commit `contracts/openapi.yaml`.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The configured browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes its dependency installation. On a macOS host, keep the host awake for the long browser check with a bounded helper such as `caffeinate`, and report any environment failure exactly without replacing the check with a narrower command.
- CLI and gate changes: from the repository root, run `python3 tools/test_battery_log_convert.py`, `java harness/gates/commit-scope.java --self-test`, and `java harness/gates/preflight.java --self-test`. Also run `java harness/gates/handoff-complete.java --self-test` if the documented gate self-test suite requires it.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`.
- Audit the final changed-path list. Only the declared implementation paths may change. Confirm no export contract, existing battery behavior, or unrelated tool behavior changed.

## One-time manual verification

None. Backend tests, CLI tests, component tests, and the configured real-browser check cover import preview/commit, merge semantics, pilot assignment, authorization, token staleness, legacy conversion, and focus behavior. If the required browser check cannot run in the environment, report the exact command and failure; do not claim manual verification.

## Acceptance criteria

1. JSON and SQLite imports merge batteries and charges by stable key, preserve existing IDs and histories, add selected pilots never remove existing associations, and match every default or per-battery override rule. `battery-import-json-sqlite` and `battery-import-merge` verify this.
2. Authorization, preview token binding, stale state rejection, atomic failure, role visibility, and audit behavior are correct and leak no unmanaged identities or private legacy values. `battery-import-authorization-api`, `battery-import-token-staleness`, and `battery-import-contract` verify this.
3. The `/data-transfer` import flow supports file/format/default pilots, existing-association display, per-battery overrides, no stale or duplicate requests, keyboard Cancel/no-request focus behavior, and authoritative counts. `battery-import-ui` and `battery-import-browser` verify this.
4. The Python converter maps the legacy SQLite schema as specified, ignores unmatched resistance rows, writes the new JSON format atomically, and its exact new tool paths are supported by the scope gate without weakening it. `battery-legacy-cli` and `battery-import-gate-extension` verify this.
5. Specifications, README, developer guidelines, tool documentation, and role guides are consistent, generated contracts and types match backend annotations, and all standard checks pass. `battery-import-documentation-review` and the standard project checks verify this.

## Optional: Specification changes

Update `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `README.md`, `backend/DEV-GUIDELINES.md`, `tools/README.md`, `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md` for the import contract, pilot assignment, legacy conversion, and role visibility. Inspect related battery, transfer, backup, and seed rules for consistency and leave no contradictory statements.
