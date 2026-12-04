# Bug-T11. Accept null connection mode in the generated backup flight schema

## Intent

The generated OpenAPI schema for backup flights rejects a null `batteryConnectionMode`. Real backups can contain null there, because flights without a connection mode are valid. The generated frontend type accepts null, so the contract and the type disagree. A client or test that checks a backup document against the contract would reject valid data.

Source: Compliance-02-20261201-2321, report `## Findings` entry 1, at revision `5c7b25888fb5421015b7264db8528d9f5dc79a61`: generated `contracts/openapi.yaml:4568-4574` gives `FlightRecord.batteryConnectionMode` as `type: [string, "null"]` with `enum: [SERIES, PARALLEL]` (no `null` member), and `contracts/openapi.yaml:4577` lists it as required; an Ajv 2020 check (`validate-flightrecord-mode.cjs` in the run folder) returns `null:false` for FlightRecord and `null:true` for FlightRequest/FlightResponse; `frontend/src/api/schema.d.ts:1263` types it as `"SERIES" | "PARALLEL" | null`; `backend/src/main/java/com/flightlog/backend/config/OpenApiConfiguration.java:72-73` applies `makeNullableEnum` only to `FlightRequest` and `FlightResponse`; `backend/src/main/java/com/flightlog/backend/datatransfer/BackupDocument.java:438-439` declares `@Schema(types = {"string", "null"}) BatteryConnectionMode batteryConnectionMode`; `docs/SPEC.md:76` states "Existing flights and clients may have an unspecified connection mode, including multi-battery flights."; `backend/SPEC.md:115` requires annotations to describe the generated contract completely, "including requiredness, nullability, formats, limits".

## Scope and contract

- `BackupDocument.flights[].batteryConnectionMode` is the required `FlightRecord.batteryConnectionMode` property. Its generated schema must accept exactly `SERIES`, `PARALLEL`, and `null`, and reject any other string. This applies through both the `FlightRecord` component and the `GET /api/data-transfers/backup` response.
- Keep the property required. Preserve the existing `FlightRequest` and `FlightResponse` schemas and generated types.
- Do not change backup import or export behavior. Reuse the existing public export regression that verifies the property is present and null for a flight without a connection mode; do not add a duplicate runtime test.
- Regenerate `contracts/openapi.yaml` as ignored review output and regenerate `frontend/src/api/schema.d.ts`; review both outputs and do not hand-edit or commit the ignored contract. The generated TypeScript property remains `"SERIES" | "PARALLEL" | null`; include a tracked declaration diff only if generation produces one.
- Coordinate shared `OpenApiConfiguration`, `FlightLogApiIntegrationTest`, and schema-test changes with [Bug-T14](./Bug-T14.md). The defects are independent; preserve both fixes when editing their shared files.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T11.md`
- `harness/tickets/done/Bug-T11.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- None. `backend/src/` and `frontend/src/` are within the built-in commit-scope allowlist.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Add a `FlightLogApiIntegrationTest` generated-OpenAPI regression that verifies the backup response references `BackupDocument`, its flight items use `FlightRecord`, and `FlightRecord.batteryConnectionMode` is required and includes `null` in its allowed values.
- Add a `frontend/src/api/schema.test.ts` Ajv regression against the actual generated `FlightRecord` component in the loaded OpenAPI document. Validate a complete record with `SERIES`, `PARALLEL`, and `null`; reject an unknown string and a record missing `batteryConnectionMode`. Assert the generated TypeScript property is exactly `"SERIES" | "PARALLEL" | null`.
- Retain the existing `BackupExportApiTest` public export assertion that a flight without a connection mode includes `batteryConnectionMode: null`; retain the existing request/response nullable-enum tests proving `FlightRequest` and `FlightResponse` remain unchanged.

Standard project checks (retain only those that apply):

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- Backend API annotation changes: from `backend/`, run `./gradlew generateOpenApi` and review `contracts/openapi.yaml`; from `frontend/`, run `npm run api:types` and review the diff.

## One-time manual verification

- None.

## Acceptance criteria (the Evaluator judges)

- The generated `FlightRecord.batteryConnectionMode` schema accepts `null`, `SERIES` and `PARALLEL`, rejects other strings, and stays required.
- The generated TypeScript type matches the contract. `FlightRequest` and `FlightResponse` schemas and types, and backup import/export runtime behavior, are unchanged.
- Applicable project checks pass.

## Optional: Specification changes

None.
