# Bug-T1. Correct the generated flight-list query contract

## Intent

`GET /api/flights` accepts ordinary query keys such as `pilotId`, `fromDate`, `page`, and `size`, but the generated OpenAPI currently describes one required query parameter named `filters` whose value is an object. The frontend sends the ordinary query keys, so generated operation types do not describe the actual request.

## Scope and contract

- Correct the backend OpenAPI annotations/model binding description so `GET /api/flights` exposes its optional query fields individually, with their actual names and date/integer formats.
- Keep runtime filtering and defaults unchanged. Derive the frontend flight-filter type from the generated operation/schema instead of duplicating its fields in `frontend/src/api/types.ts`.
- Update the frontend API wrapper to remain aligned with the generated operation query contract. Do not hand-edit `contracts/openapi.yaml`.
- Prerequisites: None.

### Scope-gate allowances

None.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Add or update a contract-generation assertion that verifies `/api/flights` has optional `pilotId`, `modelId`, `airfieldId`, `batteryId`, `fromDate`, `toDate`, `page`, and `size` query parameters, not a required `filters` parameter.
- Add or update a frontend typecheck/test assertion that the API wrapper's flight-list query keys are accepted by the generated contract type.

Standard project checks:

- Backend API annotation changes: from `backend/`, run `./gradlew test`, `./gradlew checkstyleMain`, and `./gradlew generateOpenApi`; review ignored `contracts/openapi.yaml`.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run api:types`; review generated type changes.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.

## One-time manual verification

- None.

## Acceptance criteria (the Evaluator judges)

- Generated `GET /api/flights` parameters represent the actual individually named query keys and no required object-valued `filters` parameter.
- Frontend flight filters are derived from the generated API contract, and existing flight list consumers continue to send supported filters.
- Existing filtering behavior, pagination defaults, and response shape remain unchanged.

## Optional: Specification changes

None unless the implementation discovers a genuine behavior change; any such change requires an explicit specification review.
