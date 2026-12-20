# Bug-T23. Include the battery-import pilot-ID bounds in OpenAPI

Draft from Compliance-02-20261220-1933: needs Ticket Author refinement before implementation

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/src/main/java/com/flightlog/backend/battery/BatteryImportController.java",
    "backend/src/test/java/com/flightlog/backend/OpenApiResponseRequirednessTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java",
    "frontend/src/api/schema.test.ts"
  ],
  "checks": []
}
```

## Intent

The backend specification says battery import takes repeated required `defaultPilotIds` as positive unique pilot IDs and an `assignments` part mapping battery keys to nonempty unique positive pilot ID arrays. The service rejects an empty list, duplicate IDs, or IDs below 1 with `400`. The generated OpenAPI contract describes `defaultPilotIds` as an unconstrained integer array and the `assignments` description does not state the value constraints, so schema consumers can accept requests the backend rejects.

### Source

Source: Compliance-02-20261220-1933, report `## Findings` entry 3, at revision `8bd37eb9b870628dee6d1f245841545f07845fd1`: `backend/SPEC.md:84` states "Both accept multipart `file`, required query `format=json|sqlite`, repeated required `defaultPilotIds` positive unique pilot IDs, and an optional raw JSON multipart `assignments` part mapping a battery key in the file to a nonempty unique positive pilot ID array"; `backend/SPEC.md:145` requires annotations to describe the generated OpenAPI contract completely, including limits; `backend/src/main/java/com/flightlog/backend/battery/BatteryImportController.java:60-61` and `:90-91` annotate `@Schema(description = "Default pilot IDs; repeat for each pilot") @RequestParam("defaultPilotIds") List<Long> defaultPilotIds` without bounds or uniqueness, and `:62-63` and `:92-93` describe `assignments` only as "Optional raw JSON object mapping a battery key to a pilot ID array"; `backend/src/main/java/com/flightlog/backend/battery/BatteryImportPreviewQuery.java:26-27` defines the assignment array message "nonempty array of positive unique integers", `:57-63` enforces nonempty, positive, unique assignment IDs, and `:69-77` enforces at least one unique positive default pilot ID; the regenerated ignored `contracts/openapi.yaml` gives `defaultPilotIds` as `{"type":"array","items":{"type":"integer","format":"int64"}}` with no `minItems`, `uniqueItems`, or item `minimum`; tracked `frontend/src/api/schema.d.ts:3884` and `:3945` type it as `defaultPilotIds: number[]`.

## Scope and contract

- In the generated contract, the required query parameter `defaultPilotIds` on both `POST /api/battery-transfers/preview` and `POST /api/battery-transfers/import` keeps `type: array`, `format: int64` items, and its name, location, requiredness, and description, and adds `minItems: 1`, `uniqueItems: true`, and `items.minimum: 1`. Do not add an item maximum.
- Update the `assignments` multipart part description on both operations to state that the raw JSON object maps battery keys to nonempty unique arrays of positive pilot IDs. Keep the part optional and its other schema facts unchanged.
- Preserve runtime validation and behavior for empty, duplicate, non-positive, and valid pilot ID inputs, and keep the `400` error shape.
- Do not hand-edit `contracts/openapi.yaml`. Regenerate it with `./gradlew generateOpenApi` from `backend/`, review the ignored output, then run `npm run api:types` from `frontend/` and review any tracked declaration diff.
- Do not change other battery import request fields, response schemas, authorization, or file parsing.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T23.md`
- `harness/tickets/done/Bug-T23.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- None. `backend/src/` and `frontend/src/` are within the built-in commit-scope allowlist.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- Update the battery-import OpenAPI assertions in `backend/src/test/java/com/flightlog/backend/OpenApiResponseRequirednessTest.java` or `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java` to check `defaultPilotIds` on both operations is required in the query, has `type: array`, `minItems: 1`, `uniqueItems: true`, and `items` with `type: integer`, `format: int64`, and `minimum: 1`, and that both `assignments` part descriptions state the documented value constraints.
- Extend `frontend/src/api/schema.test.ts` to validate the generated `defaultPilotIds` array schema against empty, duplicate, zero, negative, and valid positive unique arrays, and to check both operation descriptions.
- Retain the existing `BatteryImportApiTest` cases for empty, duplicate, non-positive, and valid `defaultPilotIds` and `assignments` values with unchanged `400` responses and no writes.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- Backend API annotation changes: from `backend/`, run `./gradlew generateOpenApi` and review `contracts/openapi.yaml`; from `frontend/`, run `npm run api:types` and review the tracked diff.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.

## One-time manual verification

None.

## Acceptance criteria

- The regenerated OpenAPI contract documents `defaultPilotIds` as a required query array with `minItems: 1`, `uniqueItems: true`, and `items.minimum: 1` on both battery-import operations.
- Both `assignments` multipart part descriptions state that the JSON object maps battery keys to nonempty unique arrays of positive pilot IDs.
- Runtime preview and import requests still reject empty, duplicate, or non-positive pilot IDs with `400` without writes, and valid inputs keep their existing behavior.
- `./gradlew test`, `./gradlew checkstyleMain`, `./gradlew generateOpenApi`, `npm run api:types`, `npm run typecheck`, `npm test`, and `npm run build` pass, and no unrelated schema changes appear.

## Optional: Specification changes

None.
