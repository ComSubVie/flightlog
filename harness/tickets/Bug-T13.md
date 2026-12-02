# Bug-T13. Constrain backup import mode to merge or replace in OpenAPI

## Intent

The administrator backup preview and import operations accept only `merge` or `replace` as `mode`, and reject any other value with `400`. The generated contract describes `mode` as an unconstrained string. Generated frontend types therefore allow any string, and the frontend client passes an untyped `mode`. The flight-transfer import already describes its `mode` as an enum.

Source: Compliance-02-20261201-2321, report `## Findings` entry 3, at revision `5c7b25888fb5421015b7264db8528d9f5dc79a61`: generated `contracts/openapi.yaml:1604-1609` (`POST /api/data-transfers/backup/preview`) and `contracts/openapi.yaml:1665-1670` (`POST /api/data-transfers/backup/import`) give `mode` as `type: string`, `default: merge`, with no `enum`; `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyBackupImportController.java:52` and `:77` bind `@RequestParam(defaultValue = "merge") String mode`; `backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportDispatcher.java:48-50` throws `ApiException.badRequest("Mode must be merge or replace")` for other values; `frontend/src/api/schema.d.ts:3024` and `:3089` type it as `mode?: string`; `frontend/src/services/flightlogApi.ts:194` (`previewMerge: (file: File, mode = 'merge')`) and `:201` (`importMerge: (file: File, mode: string, ...)`) use untyped strings; compare `backend/src/main/java/com/flightlog/backend/flight/FlightImportPreviewQuery.java:12-13` (`allowableValues = {"merge", "replace"}`); `backend/SPEC.md:96` states "accepts multipart `file` and optional `mode` (default `merge`)", `backend/SPEC.md:99` states "An ADMIN may explicitly select `mode=replace`", and `backend/SPEC.md:115` requires annotations to describe the generated contract completely.

## Scope and contract

- In the generated contract, `mode` on both `POST /api/data-transfers/backup/preview` and `POST /api/data-transfers/backup/import` is a query parameter with `type: string`, explicit `required: false`, `enum: [merge, replace]`, and `default: merge`; it has no `format`. Keep its name, location, requiredness, type, and default unchanged.
- Preserve runtime behavior: unsupported values still return `400`, an omitted mode still selects `merge` on both routes, and `replace` still requires its existing confirmation.
- `flightlogApi.dataTransfer.previewMerge` and `importMerge` must derive their mode types from the generated `preview` and `importLegacy` operation parameters, not a handwritten union or unrestricted `string`. Preserve the existing client call shapes, including the preview method's default `merge` and the import method's required mode argument.
- Regenerate and review ignored `contracts/openapi.yaml` and tracked `frontend/src/api/schema.d.ts`; do not hand-edit or commit the ignored contract.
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

- Extend the generated-OpenAPI assertions in `FlightLogApiIntegrationTest` to check each route's `mode` parameter name, `in: query`, explicit `required: false`, `type: string`, enum `["merge", "replace"]`, default `"merge"`, and absent `format`.
- Public regressions in `LegacyBackupImportApiTest` show an unsupported mode returns `400` with `ApiErrorResponse` on both preview and import. A second scenario omits mode from a valid preview and its matching import, verifies the preview reports `merge`, and verifies the import succeeds using the same preview token.
- In `frontend/src/services/flightlogApi.test.ts`, assert each client method's mode argument is restricted to the generated mode parameter type for its operation, not `string`; retain request tests showing preview/import paths, default and replace query values, preview token, confirmation, and multipart file serialization are unchanged. Retain the existing regressions that reject replace import without confirmation and accept a confirmed replace.

Standard project checks (retain only those that apply):

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- Backend API annotation changes: from `backend/`, run `./gradlew generateOpenApi` and review `contracts/openapi.yaml`; from `frontend/`, run `npm run api:types` and review the diff.

## One-time manual verification

- Review both client mode declarations and confirm they derive from the generated operation parameter types rather than a duplicated `'merge' | 'replace'` union. Structural type equality cannot prove that the generated declaration is the source of the type.

## Acceptance criteria (the Evaluator judges)

- Both backup operations document the optional query parameter as string enum `merge`/`replace` with default `merge`, and the generated operation types and client mode arguments reflect that constraint.
- Unsupported modes still return `400`, omitted modes still select merge, replace confirmation is unchanged, and all applicable checks pass.

## Optional: Specification changes

None.
