# Bug-T7. Mark always-present response fields as required in OpenAPI

## Intent

Generated API documentation and frontend types currently make response fields optional even when the backend always serializes them. API consumers therefore have to handle missing values that the response contract does not produce.

## Scope and contract

- Review response DTOs and their serialization behavior; mark fields that are always emitted as required in generated OpenAPI and generated frontend types.
- Keep genuinely nullable response values nullable while marking them required when the field is still always present. Do not change runtime JSON behavior or request-field optionality.
- Regenerate the ignored `contracts/openapi.yaml` and tracked `frontend/src/api/schema.d.ts`; do not hand-edit the generated contract.
- Prerequisites: None.

### Scope-gate allowances

None.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Add generated-contract assertions for representative response schemas, including `ApiErrorResponse`, a nullable response such as `PilotResponse`, and a paginated response. Assert required fields are required and nullable fields remain nullable.
- Assert generated TypeScript marks always-present response fields as non-optional and nullable response fields as nullable.
- Confirm request schemas retain their existing requiredness and optionality.

Standard project checks:

- Backend API annotation changes: from `backend/`, run `./gradlew test`, `./gradlew checkstyleMain`, and `./gradlew generateOpenApi`; review ignored `contracts/openapi.yaml`.
- From `frontend/`, run `npm run api:types`, `npm run typecheck`, `npm test`, and `npm run build`; review tracked generated types.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- None.

## Acceptance criteria (the Evaluator judges)

- Generated OpenAPI and generated TypeScript distinguish always-present response properties from optional properties and nullable values.
- Runtime API response behavior is unchanged, and request requiredness is unchanged.
- Existing tests and applicable standard project checks pass.

## Optional: Specification changes

None unless the approved specifications require clarification.
