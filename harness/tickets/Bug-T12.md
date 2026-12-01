# Bug-T12. Document only applicable error statuses on authentication operations

Draft from Compliance-02-20261201-2321: needs Ticket Author refinement before implementation

## Intent

The generated contract documents the same 400, 401 and 409 errors on both public authentication operations. Registration cannot return "Invalid credentials" (401), and login cannot return "Username conflict" (409). Client authors and generated docs are told about errors that never happen.

Source: Compliance-02-20261201-2321, report `## Findings` entry 2, at revision `5c7b25888fb5421015b7264db8528d9f5dc79a61`: `backend/src/main/java/com/flightlog/backend/auth/AuthController.java:19` applies class-level `@PublicApiErrors`, which `backend/src/main/java/com/flightlog/backend/common/web/PublicApiErrors.java:14-24` defines as `400` "Invalid input", `401` "Invalid credentials", and `409` "Username conflict"; generated `contracts/openapi.yaml:1999` and `:2005` document 401 and 409 for `POST /api/auth/register`, and `contracts/openapi.yaml:2036` and `:2042` document 401 and 409 for `POST /api/auth/login`; `backend/src/main/java/com/flightlog/backend/auth/AuthService.java:32-33` makes register throw only `ApiException.conflict("Username is already in use")`, while `AuthService.java:41-47` makes login a read-only transaction that throws only `HttpStatus.UNAUTHORIZED`; `backend/src/main/java/com/flightlog/backend/security/SecurityConfiguration.java:28-29` permits `/api/auth/**` and `backend/src/main/java/com/flightlog/backend/security/JwtAuthenticationFilter.java:32-44` never rejects a request; `backend/SPEC.md:13` states "An operation documents the applicable statuses and validation constraints in its annotations; do not claim every standard error status applies to every endpoint."

## Scope and contract

- `POST /api/auth/register` documents `400` and `409` (username conflict), with the `ApiErrorResponse` content, and no `401`.
- `POST /api/auth/login` documents `400` and `401` (invalid credentials), with the `ApiErrorResponse` content, and no `409`.
- Do not change success responses, request schemas, authentication behavior, or other operations' error documentation.
- Before changing annotations, list every concrete error source for each operation, including validation, shared exception mappings and persistence constraints. Do not add induced-race tests or blanket standard statuses.
- Regenerate and review `contracts/openapi.yaml` (ignored) and `frontend/src/api/schema.d.ts` (tracked).
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T12.md`
- `harness/tickets/done/Bug-T12.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- None. `backend/src/` and `frontend/src/` are within the built-in commit-scope allowlist.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- A backend OpenAPI test asserts the exact error status set for each operation: `{400, 409}` for register and `{400, 401}` for login, each with `ApiErrorResponse` content.
- Public HTTP tests show that a duplicate-username registration returns `409` and a wrong-password login returns `401`, each with the `ApiErrorResponse` shape. Reuse existing tests where they already assert this; the audit did not confirm an existing duplicate-username `409` test.

Standard project checks (retain only those that apply):

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Frontend changes (only if the regenerated types change): from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- Backend API annotation changes: from `backend/`, run `./gradlew generateOpenApi` and review `contracts/openapi.yaml`; from `frontend/`, run `npm run api:types` and review the diff.

## One-time manual verification

- None.

## Acceptance criteria (the Evaluator judges)

- The generated contract lists 400/409 for register and 400/401 for login, and nothing else changes in the contract.
- Runtime authentication behavior is unchanged, and applicable project checks pass.

## Optional: Specification changes

None.
