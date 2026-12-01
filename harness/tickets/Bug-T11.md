# Bug-T11. Accept null connection mode in the generated backup flight schema

Draft from Compliance-02-20261201-2321: needs Ticket Author refinement before implementation

## Intent

The generated OpenAPI schema for backup flights rejects a null `batteryConnectionMode`. Real backups can contain null there, because flights without a connection mode are valid. The generated frontend type accepts null, so the contract and the type disagree. A client or test that checks a backup document against the contract would reject valid data.

Source: Compliance-02-20261201-2321, report `## Findings` entry 1, at revision `5c7b25888fb5421015b7264db8528d9f5dc79a61`: generated `contracts/openapi.yaml:4568-4574` gives `FlightRecord.batteryConnectionMode` as `type: [string, "null"]` with `enum: [SERIES, PARALLEL]` (no `null` member), and `contracts/openapi.yaml:4577` lists it as required; an Ajv 2020 check (`validate-flightrecord-mode.cjs` in the run folder) returns `null:false` for FlightRecord and `null:true` for FlightRequest/FlightResponse; `frontend/src/api/schema.d.ts:1263` types it as `"SERIES" | "PARALLEL" | null`; `backend/src/main/java/com/flightlog/backend/config/OpenApiConfiguration.java:72-73` applies `makeNullableEnum` only to `FlightRequest` and `FlightResponse`; `backend/src/main/java/com/flightlog/backend/datatransfer/BackupDocument.java:438-439` declares `@Schema(types = {"string", "null"}) BatteryConnectionMode batteryConnectionMode`; `docs/SPEC.md:76` states "Existing flights and clients may have an unspecified connection mode, including multi-battery flights."; `backend/SPEC.md:115` requires annotations to describe the generated contract completely, "including requiredness, nullability, formats, limits".

## Scope and contract

- Backup `FlightRecord.batteryConnectionMode` is a required property that is nullable. Its generated schema must accept `SERIES`, `PARALLEL`, and `null`, and reject any other string. This applies wherever the schema is used: the `GET /api/data-transfers/backup` response and the `BackupDocument` component.
- Keep the property required. Keep `FlightRequest` and `FlightResponse` unchanged.
- Regenerate `contracts/openapi.yaml` (ignored, not committed) and `frontend/src/api/schema.d.ts` (tracked), then review the diff. The generated TypeScript type should stay `"SERIES" | "PARALLEL" | null`.
- Do not change backup import/export runtime behavior.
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

- A backend OpenAPI test (for example next to the existing FlightRequest/FlightResponse nullable-enum assertions in `FlightLogApiIntegrationTest`) asserts that `FlightRecord.batteryConnectionMode` is required and that its enum includes `null`.
- A frontend generated-schema test (`frontend/src/api/schema.test.ts`, using the existing Ajv validator) validates the actual generated `FlightRecord` schema: `SERIES`, `PARALLEL` and `null` pass, and an unknown string fails.
- A backup export regression shows that a flight with no connection mode is exported with `batteryConnectionMode: null`.

Standard project checks (retain only those that apply):

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- Backend API annotation changes: from `backend/`, run `./gradlew generateOpenApi` and review `contracts/openapi.yaml`; from `frontend/`, run `npm run api:types` and review the diff.

## One-time manual verification

- None.

## Acceptance criteria (the Evaluator judges)

- The generated `FlightRecord.batteryConnectionMode` schema accepts `null`, `SERIES` and `PARALLEL`, rejects other strings, and stays required.
- The generated TypeScript type matches the contract. FlightRequest/FlightResponse schemas and backup runtime behavior are unchanged.
- Applicable project checks pass.

## Optional: Specification changes

None.
