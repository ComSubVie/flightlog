# Bug-T13. Constrain backup import mode to merge or replace in OpenAPI

Draft from Compliance-02-20261201-2321: needs Ticket Author refinement before implementation

## Intent

The administrator backup preview and import operations accept only `merge` or `replace` as `mode`, and reject any other value with `400`. The generated contract describes `mode` as an unconstrained string. Generated frontend types therefore allow any string, and the frontend client passes an untyped `mode`. The flight-transfer import already describes its `mode` as an enum.

Source: Compliance-02-20261201-2321, report `## Findings` entry 3, at revision `5c7b25888fb5421015b7264db8528d9f5dc79a61`: generated `contracts/openapi.yaml:1604-1609` (`POST /api/data-transfers/backup/preview`) and `contracts/openapi.yaml:1665-1670` (`POST /api/data-transfers/backup/import`) give `mode` as `type: string`, `default: merge`, with no `enum`; `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyBackupImportController.java:52` and `:77` bind `@RequestParam(defaultValue = "merge") String mode`; `backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportDispatcher.java:48-50` throws `ApiException.badRequest("Mode must be merge or replace")` for other values; `frontend/src/api/schema.d.ts:3024` and `:3089` type it as `mode?: string`; `frontend/src/services/flightlogApi.ts:194` (`previewMerge: (file: File, mode = 'merge')`) and `:201` (`importMerge: (file: File, mode: string, ...)`) use untyped strings; compare `backend/src/main/java/com/flightlog/backend/flight/FlightImportPreviewQuery.java:12-13` (`allowableValues = {"merge", "replace"}`); `backend/SPEC.md:96` states "accepts multipart `file` and optional `mode` (default `merge`)", `backend/SPEC.md:99` states "An ADMIN may explicitly select `mode=replace`", and `backend/SPEC.md:115` requires annotations to describe the generated contract completely.

## Scope and contract

- In the generated contract, the `mode` query parameter of `POST /api/data-transfers/backup/preview` and `POST /api/data-transfers/backup/import` is optional and has `enum: [merge, replace]` and `default: merge`. Its name, location, explicit `required: false` and type stay the same.
- Runtime behavior is unchanged, including `400` for an unsupported mode, the default `merge`, and replace confirmation.
- Regenerate and review `contracts/openapi.yaml` (ignored) and `frontend/src/api/schema.d.ts` (tracked). `flightlogApi.dataTransfer.previewMerge` and `importMerge` take their `mode` type from the generated operation parameter, not an untyped `string`.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T13.md`
- `harness/tickets/done/Bug-T13.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- None. `backend/src/` and `frontend/src/` are within the built-in commit-scope allowlist.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- A backend OpenAPI test checks each operation's `mode` parameter: name, `in: query`, explicit `required: false`, `type: string`, `enum [merge, replace]` and `default: merge`.
- Public HTTP tests show that an unsupported `mode` still returns `400` on preview and import, and that omitting `mode` still uses merge.
- A frontend type test (for example in `frontend/src/api/schema.test.ts`) shows that the generated `mode` type is `'merge' | 'replace' | undefined`, and `npm run typecheck` proves the client uses it.

Standard project checks (retain only those that apply):

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- Backend API annotation changes: from `backend/`, run `./gradlew generateOpenApi` and review `contracts/openapi.yaml`; from `frontend/`, run `npm run api:types` and review the diff.

## One-time manual verification

- None.

## Acceptance criteria (the Evaluator judges)

- Both backup operations document `mode` as the `merge`/`replace` enum with default `merge`, and the generated types and client reflect it.
- Runtime behavior is unchanged, and applicable project checks pass.

## Optional: Specification changes

None.
