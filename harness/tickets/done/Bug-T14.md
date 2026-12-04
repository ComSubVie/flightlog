# Bug-T14. Mark the flight-import preview scope as nullable in OpenAPI

## Intent

A merge-mode flight-import preview returns `scope: null`. The backend DTO annotation declares the property nullable, but the generated contract makes `scope` a required, non-null `FlightImportScope` reference. The generated frontend type therefore says `scope` is always an object. A merge preview response fails validation against the contract, and frontend code checks for a value the type says always exists.

Source: Compliance-02-20261201-2321, report `## Findings` entry 4, at revision `5c7b25888fb5421015b7264db8528d9f5dc79a61`: `backend/src/main/java/com/flightlog/backend/flight/FlightImportPreviewResponse.java:5` requires `scope`, and `:7` declares `@Schema(nullable = true) FlightImportScope scope`; `backend/src/main/java/com/flightlog/backend/flight/FlightImportPreviewQuery.java:63-65` builds `scope` only for `mode=replace` and otherwise passes `null`; `backend/src/main/java/com/flightlog/backend/flight/FlightImportService.java:42` returns `request.scope()` in the preview response; generated `contracts/openapi.yaml:3693-3694` gives `scope` as a bare `$ref: "#/components/schemas/FlightImportScope"`, and `contracts/openapi.yaml:3701` makes it required; an Ajv 2020 check of the generated schema (`validate-preview-scope.cjs` in the run folder) rejects a merge body with `"/scope must be object"`; `frontend/src/api/schema.d.ts:939` types `scope: components["schemas"]["FlightImportScope"];` with no `null`; `frontend/src/features/resources/ResourceListView.vue:130` guards with `v-if="importPreview.scope"`; `backend/SPEC.md:115` requires annotations to describe the generated contract completely, "including requiredness, nullability".

## Scope and contract

- Make the generated `FlightImportPreviewResponse.scope` schema match the actual response: required, accepting `null` (merge mode) and a valid `FlightImportScope` object (replace mode), and rejecting other values. The generated TypeScript type becomes `FlightImportScope | null`.
- Do not change the preview's runtime behavior, other `FlightImportPreviewResponse` properties, or the `FlightImportScope` component.
- Validate the actual generated combined OpenAPI schema semantically; keyword presence alone is insufficient. `scope` stays required while accepting null or a valid object.
- Regenerate and review ignored `contracts/openapi.yaml` and tracked `frontend/src/api/schema.d.ts`; do not hand-edit or commit the ignored contract. Fix any frontend type errors caused by the corrected type without changing UI behavior.
- Coordinate shared `OpenApiConfiguration`, `FlightLogApiIntegrationTest`, and schema-test changes with [Bug-T11](../Bug-T11.md). The defects are independent; preserve both fixes when editing their shared files.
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

- Public HTTP regressions in `FlightImportApiTest` assert that a merge preview returns `scope: null` and a successful replace preview returns the selected pilot keys and requested dates in its scope object.
- Extend the generated-OpenAPI assertions in `FlightLogApiIntegrationTest` to verify that the preview operation's `200` response references `FlightImportPreviewResponse` and that `scope` remains required.
- A `frontend/src/api/schema.test.ts` Ajv regression validates complete responses against the actual generated `FlightImportPreviewResponse` schema, including references. A response with `scope: null` and one with a valid scope object pass; a non-object value and a missing `scope` property fail. Assert the generated type is `FlightImportScope | null` and that `scope` is not optional.

Standard project checks (retain only those that apply):

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- Backend API annotation changes: from `backend/`, run `./gradlew generateOpenApi` and review `contracts/openapi.yaml`; from `frontend/`, run `npm run api:types` and review the diff.

## One-time manual verification

- None.

## Acceptance criteria (the Evaluator judges)

- The generated contract and types accept the actual merge (`null`) and replace (object) preview `scope` values, reject other values, and keep `scope` required.
- Runtime behavior is unchanged, and applicable project checks pass.

## Optional: Specification changes

None.
