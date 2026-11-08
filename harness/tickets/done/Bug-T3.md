# Bug-T3. Mark nullable API fields in the generated schema

## Intent

Nullable Java request/response record fields are emitted as optional non-null OpenAPI properties. Generated TypeScript consequently permits omission but not explicit `null`, despite the backend accepting or returning null for those fields.

## Scope and contract

- Review nullable request/response fields, including optional `FlightRequest.event`, `ModelRequest.buildDate`, `PilotResponse.description` and `registration`, `ModelResponse.buildDate`, and `FlightResponse.event`.
- Represent optionality and nullability separately in generated OpenAPI and frontend types; do not change runtime serialization or request behavior.
- Regenerate the ignored OpenAPI and tracked frontend types; do not hand-edit `contracts/openapi.yaml`.
- Prerequisites: None.

### Scope-gate allowances

None.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Add or update generated-contract assertions proving the listed properties permit null while remaining optional where applicable.
- Add or update serialization/request tests for representative null values so the schema matches the existing HTTP behavior.

Standard project checks:

- Backend API annotation changes: from `backend/`, run `./gradlew test`, `./gradlew checkstyleMain`, and `./gradlew generateOpenApi`; review ignored `contracts/openapi.yaml`.
- From `frontend/`, run `npm run api:types`, `npm run typecheck`, `npm test`, and `npm run build`; review tracked generated types.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.

## One-time manual verification

- None.

## Acceptance criteria (the Evaluator judges)

- OpenAPI and generated TypeScript distinguish nullable values from omitted properties for all applicable fields.
- Runtime JSON/request behavior remains unchanged and is accurately represented.
- Existing tests and standard project checks pass.

## Optional: Specification changes

None unless the approved specifications require clarification.
