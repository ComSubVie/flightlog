# Bug-T12. Document only applicable error statuses on authentication operations

## Intent

The generated contract documents the same 400, 401 and 409 errors on both public authentication operations. Registration cannot return "Invalid credentials" (401), and login cannot return "Username conflict" (409). Client authors and generated docs are told about errors that never happen.

Source: Compliance-02-20261201-2321, report `## Findings` entry 2, at revision `5c7b25888fb5421015b7264db8528d9f5dc79a61`: `backend/src/main/java/com/flightlog/backend/auth/AuthController.java:19` applies class-level `@PublicApiErrors`, which `backend/src/main/java/com/flightlog/backend/common/web/PublicApiErrors.java:14-24` defines as `400` "Invalid input", `401` "Invalid credentials", and `409` "Username conflict"; generated `contracts/openapi.yaml:1999` and `:2005` document 401 and 409 for `POST /api/auth/register`, and `contracts/openapi.yaml:2036` and `:2042` document 401 and 409 for `POST /api/auth/login`; `backend/src/main/java/com/flightlog/backend/auth/AuthService.java:32-33` makes register throw only `ApiException.conflict("Username is already in use")`, while `AuthService.java:41-47` makes login a read-only transaction that throws only `HttpStatus.UNAUTHORIZED`; `backend/src/main/java/com/flightlog/backend/security/SecurityConfiguration.java:28-29` permits `/api/auth/**` and `backend/src/main/java/com/flightlog/backend/security/JwtAuthenticationFilter.java:32-44` never rejects a request; `backend/SPEC.md:13` states "An operation documents the applicable statuses and validation constraints in its annotations; do not claim every standard error status applies to every endpoint."

## Scope and contract

- Document exactly these operation-specific outcomes and preserve their existing success responses: registration returns `201`, with errors `400` and `409`; login returns `200`, with errors `400` and `401`. Every documented error response uses `application/json` and `ApiErrorResponse`.
- The source-backed status matrix is: registration's `@Valid RegisterRequest` and request parsing map to `400`; `AuthService.register` returns conflict for an existing username, and the database username uniqueness constraint also maps a write conflict through `ApiExceptionHandler` to `409`. `/api/auth/**` is public, so authentication is not a registration error. Login's `@Valid LoginRequest` and request parsing map to `400`; `AuthService.login` maps both an unknown username and a password mismatch to `401`. Login is read-only and has no username-conflict write path, so it does not document `409`.
- Remove the shared registration/login error declarations that cause both operations to advertise the same statuses, and document only the matrix above. Do not change runtime authentication, request or success schemas, or other operations' error documentation.
- Cover each operation with a distinct public error path: duplicate-username registration returns `409`, and wrong-password login returns `401`. Keep the existing validation regressions for `400`. Do not add induced-race tests or blanket standard statuses.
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

- Extend the generated-OpenAPI assertions in `FlightLogApiIntegrationTest` to check the exact response-code sets: `{201, 400, 409}` for `POST /api/auth/register` and `{200, 400, 401}` for `POST /api/auth/login`; success responses still reference `AuthResponse`, and each error response has `application/json` content referencing `ApiErrorResponse`.
- Public HTTP regressions assert duplicate-username registration returns `409` with the `ApiErrorResponse` fields and wrong-password login returns `401` with the same error shape. Reuse existing validation tests for `400`; add the missing duplicate-username case.

Standard project checks (retain only those that apply):

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Backend API annotation changes: from `backend/`, run `./gradlew generateOpenApi` and review `contracts/openapi.yaml`; from `frontend/`, run `npm run api:types` and review the tracked declaration diff.
- Run `npm run typecheck`, `npm test`, and `npm run build` from `frontend/` after regenerating the operation declarations.

## One-time manual verification

- None.

## Acceptance criteria (the Evaluator judges)

- The generated contract lists only `201`, `400`, and `409` for registration and only `200`, `400`, and `401` for login; each error response references `ApiErrorResponse`, and unrelated operation documentation is unchanged.
- Runtime authentication behavior is unchanged, and applicable project checks pass.

## Optional: Specification changes

None.
