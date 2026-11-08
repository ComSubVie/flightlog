# Bug-T5. Scope OpenAPI error responses to applicable operations

## Intent

The shared `@StandardApiErrors` annotation adds 400, 401, 403, 404, and 409 responses to every protected endpoint, including reads with no conflict behavior. This contradicts the backend contract rule that operations document only applicable statuses.

## Scope and contract

- Review protected operations and document only applicable error statuses while retaining the correct `ApiErrorResponse` schema for each documented API error.
- Preserve actual backend status behavior, authentication/security requirements, and endpoint authorization.
- Regenerate the ignored OpenAPI and tracked frontend types; do not hand-edit `contracts/openapi.yaml`.
- Prerequisites: None.

### Scope-gate allowances

None.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Add or update generated-contract assertions for representative read, write, image, and conflict-capable operations, verifying applicable status codes and `ApiErrorResponse` bodies.
- Retain existing HTTP tests confirming actual error responses and authorization behavior.

Standard project checks:

- Backend API annotation changes: from `backend/`, run `./gradlew test`, `./gradlew checkstyleMain`, and `./gradlew generateOpenApi`; review ignored `contracts/openapi.yaml`.
- From `frontend/`, run `npm run api:types`, `npm run typecheck`, `npm test`, and `npm run build`; review tracked generated types.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.

## One-time manual verification

- None.

## Acceptance criteria (the Evaluator judges)

- OpenAPI lists only applicable error statuses for each operation and uses the API error schema wherever applicable.
- Runtime API behavior and authorization do not change.
- Existing tests and standard project checks pass.

## Optional: Specification changes

None; follow the existing rule in `backend/SPEC.md` §1 against claiming every standard error status for every operation.
