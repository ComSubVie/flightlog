# Bug-T8. Document forbidden responses only for applicable operations

## Intent

`@ProtectedApi` applies the shared `@StandardApiErrors` annotation to every protected controller, so generated OpenAPI documents `403` even for operations whose service authorization requires only an authenticated user. For example, `GET /api/pilots` requires authentication but does not restrict the caller's role. This leaves an inapplicable error response in the API contract despite Bug-T5's requirement to document only applicable statuses.

## Scope and contract

- Audit every protected API operation for a concrete authorization rule that can reject an authenticated caller. Document `403` only on operations where that rule can produce an authorization failure; remove inherited blanket `403` documentation from operations without such a path.
- In particular, `GET /api/pilots` must not document `403`. Preserve `403` documentation for role-restricted or resource-authorization operations where an authenticated caller can be denied.
- Keep runtime authorization and HTTP behavior, bearer security requirements, all other applicable response statuses, and `ApiErrorResponse` schemas unchanged. Do not weaken authorization or remove `403` from operations where it applies.
- Update durable generated-contract assertions to cover `GET /api/pilots`, representative operations with role/resource authorization failures, and the remaining protected operations' response declarations so an inherited blanket `403` cannot pass unnoticed. Confirm actual denied requests still return `403` where applicable.
- Regenerate the ignored `contracts/openapi.yaml` and tracked `frontend/src/api/schema.d.ts`; review both generated outputs and do not hand-edit the OpenAPI contract.
- Prerequisites: None. This ticket follows the miss documented in `harness/runs/Compliance-02-20261109-0850/report.md`; Bug-T5 is complete but did not remove the shared `403` declaration.

### Scope-gate allowances

None.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Generated-contract tests assert `GET /api/pilots` does not declare `403`, assert `403` with `ApiErrorResponse` remains on representative role-restricted and resource-authorization operations, and inspect all protected operations to ensure each declared `403` maps to a concrete authorization rule.
- Public HTTP authorization tests confirm an authenticated caller can read the pilot list and that an authenticated caller denied by a role or resource rule still receives the existing `403` response.
- Assert generated frontend types reflect the corrected operation-level error declarations without changing success response types or request types.

Standard project checks:

- Backend API annotation changes: from `backend/`, run `./gradlew test`, `./gradlew checkstyleMain`, and `./gradlew generateOpenApi`; review ignored `contracts/openapi.yaml`.
- From `frontend/`, run `npm run api:types`, `npm run typecheck`, `npm test`, and `npm run build`; review tracked generated types.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- None.

## Acceptance criteria (the Evaluator judges)

- Generated OpenAPI documents `403` only for protected operations with a concrete authenticated-caller authorization failure path; `GET /api/pilots` does not declare `403`.
- Protected operations that can reject a caller retain the applicable `403` response and `ApiErrorResponse` schema.
- Runtime authorization behavior, bearer security, other applicable response declarations, success schemas, and request schemas remain unchanged.
- Generated OpenAPI and tracked frontend types match the corrected contract, and all applicable project checks pass.

## Optional: Specification changes

None; `backend/SPEC.md` §1 already requires documenting only error statuses applicable to each operation.
