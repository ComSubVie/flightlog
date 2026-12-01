# Bug-T14. Mark the flight-import preview scope as nullable in OpenAPI

Draft from Compliance-02-20261201-2321: needs Ticket Author refinement before implementation

## Intent

A merge-mode flight-import preview returns `scope: null`. The backend DTO annotation declares the property nullable, but the generated contract makes `scope` a required, non-null `FlightImportScope` reference. The generated frontend type therefore says `scope` is always an object. A merge preview response fails validation against the contract, and frontend code checks for a value the type says always exists.

Source: Compliance-02-20261201-2321, report `## Findings` entry 4, at revision `5c7b25888fb5421015b7264db8528d9f5dc79a61`: `backend/src/main/java/com/flightlog/backend/flight/FlightImportPreviewResponse.java:5` requires `scope`, and `:7` declares `@Schema(nullable = true) FlightImportScope scope`; `backend/src/main/java/com/flightlog/backend/flight/FlightImportPreviewQuery.java:63-65` builds `scope` only for `mode=replace` and otherwise passes `null`; `backend/src/main/java/com/flightlog/backend/flight/FlightImportService.java:42` returns `request.scope()` in the preview response; generated `contracts/openapi.yaml:3693-3694` gives `scope` as a bare `$ref: "#/components/schemas/FlightImportScope"`, and `contracts/openapi.yaml:3701` makes it required; an Ajv 2020 check of the generated schema (`validate-preview-scope.cjs` in the run folder) rejects a merge body with `"/scope must be object"`; `frontend/src/api/schema.d.ts:939` types `scope: components["schemas"]["FlightImportScope"];` with no `null`; `frontend/src/features/resources/ResourceListView.vue:130` guards with `v-if="importPreview.scope"`; `backend/SPEC.md:115` requires annotations to describe the generated contract completely, "including requiredness, nullability".

## Scope and contract

- Make the generated `FlightImportPreviewResponse.scope` schema match the actual response: required, accepting `null` (merge mode) and a valid `FlightImportScope` object (replace mode), and rejecting other values. The generated TypeScript type becomes `FlightImportScope | null`.
- Do not change the preview's runtime behavior, other `FlightImportPreviewResponse` properties, or the `FlightImportScope` component.
- Use the actual generated combined schema for semantic validation. Do not rely only on keyword presence.
- Regenerate and review `contracts/openapi.yaml` (ignored) and `frontend/src/api/schema.d.ts` (tracked). Fix any frontend type errors that the corrected type exposes, without changing UI behavior.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T14.md`
- `harness/tickets/done/Bug-T14.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- None. `backend/src/` and `frontend/src/` are within the built-in commit-scope allowlist.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- A public HTTP regression shows that a merge-mode `POST /api/flight-transfers/preview` response includes `scope` with value `null`, and a replace-mode preview returns the scope object.
- A frontend generated-schema test (`frontend/src/api/schema.test.ts`, using the existing Ajv validator) validates both bodies against the actual generated `FlightImportPreviewResponse`: `scope: null` and a valid scope object pass, and a non-object, non-null `scope` fails. A type assertion shows `FlightImportPreviewResponse['scope']` is `FlightImportScope | null`.

Standard project checks (retain only those that apply):

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- Backend API annotation changes: from `backend/`, run `./gradlew generateOpenApi` and review `contracts/openapi.yaml`; from `frontend/`, run `npm run api:types` and review the diff.

## One-time manual verification

- None.

## Acceptance criteria (the Evaluator judges)

- The generated contract and types accept the actual merge (`null`) and replace (object) preview `scope` values, and keep `scope` required.
- Runtime behavior is unchanged, and applicable project checks pass.

## Optional: Specification changes

None.
