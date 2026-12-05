# Bug-T15. Use generated API types for remaining hand-written frontend request shapes

## Intent

The frontend specification requires API types to come from the generated OpenAPI declarations. Some request shapes in the frontend API service are still written by hand, or typed more loosely than the contract. If the contract changes, these call sites can drift without a type error.

Source: Compliance-02-20261201-2321, report `## Findings` entry 6, at revision `5c7b25888fb5421015b7264db8528d9f5dc79a61`: `frontend/SPEC.md:76` states "Use the generated OpenAPI contract for API types and endpoint details. Do not hard-code duplicated request or response models when generated types are available."; `frontend/src/services/flightlogApi.ts:85` declares `addPilot: (id: number, data: { pilotId: number })` although `frontend/src/api/types.ts:14` exports the generated `ModelPilotRequest` (`frontend/src/api/schema.d.ts:922`); `frontend/src/services/flightlogApi.ts:113-114` posts an untyped `{ pilotId }` body to `/api/airfields/${id}/shares` although the generated `AirfieldShareRequest` exists (`frontend/src/api/schema.d.ts:1026`); `frontend/src/services/flightlogApi.ts:47-55`, `:143-148` and `:157-163` hand-write `format: 'csv' | 'xlsx'` and `mode?: 'merge' | 'replace'` query shapes for flight import although the generated `previewFlightImport` and import operations define them (`frontend/src/api/schema.d.ts:2873`, `:2875`, `:2951`, `:2953`); `frontend/src/services/flightlogApi.ts:213-220` types the comments/audit `type` as `string` although the generated `entityType` path parameter is the enum `"pilots" | "models" | "airfields" | "flights" | "batteries" | "maintenance"` (`frontend/src/api/schema.d.ts:2194`, `:2245`, `:3893`).

## Scope and contract

- In `flightlogApi.models.addPilot`, derive the request-body type from the generated `ModelPilotRequest` schema or operation declaration instead of `{ pilotId: number }`.
- In `flightlogApi.airfields.addShare`, type the submitted body as the generated `AirfieldShareRequest`; preserve the existing public `(id, pilotId)` call shape and exact payload.
- Derive the format, mode, pilot-key, date, preview-token, and confirmation types used by `flightlogApi.flightTransfers.previewImport`, `import`, and their query serializer from the generated preview/import operation declarations. Do not duplicate their property types or enum values.
- Type the entity-name argument of `flightlogApi.comments.list`, `comments.add`, and `audit.list` from their generated path parameter declarations instead of `string`. The generated path declarations use the same structural entity-name union; do not require distinct nominal or branded types.
- Preserve request URLs, methods, bodies, query serialization (including repeated `pilotKeys`), defaults, and UI behavior.
- Out of scope: `flightlogApi.dataTransfer.previewMerge` and `importMerge` mode typing, which [Bug-T13](./Bug-T13.md) owns; all backend code and OpenAPI changes. Both tickets edit `flightlogApi.ts`, so preserve Bug-T13's changes and do not modify those two methods here.
- Prerequisites: None. Coordinate the shared `flightlogApi.ts` and test-file edits with [Bug-T13](./Bug-T13.md).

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

- In `frontend/src/services/flightlogApi.test.ts`, add type-level assertions that `models.addPilot`'s body parameter matches the generated `ModelPilotRequest` schema; the separate format and import `previewToken` arguments and remaining options derive from the respective `previewFlightImport` and `importFlights` query declarations; and `comments.list`, `comments.add`, and `audit.list` use the generated path `entityType` types.
- Keep `airfields.addShare`'s scalar `pilotId` call signature and ensure its request body is checked against `AirfieldShareRequest`. Runtime service tests assert the model association and airfield share routes and JSON bodies are unchanged.
- Add runtime service tests for comment list/add and audit list requests that assert supported entity names produce the same paths, methods, and comment body. Retain the existing flight-import request tests for query defaults, repeated `pilotKeys`, dates, token, confirmation, and multipart file serialization.
- `npm run typecheck` must reject any service parameter widened to unrestricted `string` or any request shape inconsistent with its generated declaration.

Standard project checks (retain only those that apply):

- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.

## One-time manual verification

- Inspect the listed service declarations to confirm they reference generated schema or operation types rather than structurally identical hand-written types. TypeScript equality tests cannot prove the named source of a structurally identical type. Confirm the shared type aliases do not require nominal distinctions between the generated comments and audit path parameters.

## Acceptance criteria (the Evaluator judges)

- Each listed `flightlogApi` method uses the matching generated request, query, or path parameter type, and its supported values stay limited to those in the generated contract.
- Runtime requests are unchanged, and applicable frontend checks pass.

## Optional: Specification changes

None.
