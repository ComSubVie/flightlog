# Bug-T15. Use generated API types for remaining hand-written frontend request shapes

Draft from Compliance-02-20261201-2321: needs Ticket Author refinement before implementation

## Intent

The frontend specification requires API types to come from the generated OpenAPI declarations. Some request shapes in the frontend API service are still written by hand, or typed more loosely than the contract. If the contract changes, these call sites can drift without a type error.

Source: Compliance-02-20261201-2321, report `## Findings` entry 6, at revision `5c7b25888fb5421015b7264db8528d9f5dc79a61`: `frontend/SPEC.md:76` states "Use the generated OpenAPI contract for API types and endpoint details. Do not hard-code duplicated request or response models when generated types are available."; `frontend/src/services/flightlogApi.ts:85` declares `addPilot: (id: number, data: { pilotId: number })` although `frontend/src/api/types.ts:14` exports the generated `ModelPilotRequest` (`frontend/src/api/schema.d.ts:922`); `frontend/src/services/flightlogApi.ts:113-114` posts an untyped `{ pilotId }` body to `/api/airfields/${id}/shares` although the generated `AirfieldShareRequest` exists (`frontend/src/api/schema.d.ts:1026`); `frontend/src/services/flightlogApi.ts:47-55`, `:143-148` and `:157-163` hand-write `format: 'csv' | 'xlsx'` and `mode?: 'merge' | 'replace'` query shapes for flight import although the generated `previewFlightImport` and import operations define them (`frontend/src/api/schema.d.ts:2873`, `:2875`, `:2951`, `:2953`); `frontend/src/services/flightlogApi.ts:213-220` types the comments/audit `type` as `string` although the generated `entityType` path parameter is the enum `"pilots" | "models" | "airfields" | "flights" | "batteries" | "maintenance"` (`frontend/src/api/schema.d.ts:2194`, `:2245`, `:3893`).

## Scope and contract

- Change the listed `flightlogApi` functions to take their request-body, query-parameter and path-parameter types from the generated declarations (`components`/`paths`/`operations` or aliases in `frontend/src/api/types.ts`): model pilot association, airfield share creation, flight-import preview/commit query options, and comments/audit entity type.
- Request paths, query serialization (including repeated `pilotKeys`), payloads and UI behavior stay the same.
- Out of scope: the backup `mode` parameter of `flightlogApi.dataTransfer` (covered by Bug-T13, which depends on a contract change), all backend code, and generated files.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T15.md`
- `harness/tickets/done/Bug-T15.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- None. `frontend/src/` is within the built-in commit-scope allowlist.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Type-level tests (for example `expectTypeOf` in a frontend test) assert that each listed `flightlogApi` parameter type equals the matching generated type.
- Existing frontend tests for these calls keep passing, and request paths and query strings stay the same, including repeated `pilotKeys`.

Standard project checks (retain only those that apply):

- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.

## One-time manual verification

- None.

## Acceptance criteria (the Evaluator judges)

- No listed `flightlogApi` call hand-writes a request shape or loosens a contracted enum when a generated type is available.
- Runtime requests are unchanged, and applicable frontend checks pass.

## Optional: Specification changes

None.
