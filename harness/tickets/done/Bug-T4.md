# Bug-T4. Document model-image upload limits in OpenAPI

## Intent

The approved backend specification defines image format, file-size, dimension, and pixel-count limits, but the generated upload request only says that a required binary `file` part exists. API consumers cannot discover the full validation contract from OpenAPI.

## Scope and contract

- Document the `PUT /api/models/{id}/image` upload's JPEG/PNG acceptance, 5 MiB size cap, 4096-pixel per-dimension cap, 16-megapixel source cap, and applicable 400 `ApiErrorResponse`.
- Keep image acceptance, normalization, storage, and authorization behavior unchanged.
- Express constraints in annotations/OpenAPI descriptions or supported schema metadata; regenerate the ignored contract and frontend types. Do not hand-edit `contracts/openapi.yaml`.
- Prerequisites: None.

### Scope-gate allowances

None.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Add or update a generated-contract assertion that checks the upload request documents the file constraints and 400 error shape.
- Retain or add backend validation tests for supported formats, size/dimension/pixel boundaries, and rejected corrupt/unsupported images.

Standard project checks:

- Backend API annotation changes: from `backend/`, run `./gradlew test`, `./gradlew checkstyleMain`, and `./gradlew generateOpenApi`; review ignored `contracts/openapi.yaml`.
- From `frontend/`, run `npm run api:types`, `npm run typecheck`, `npm test`, and `npm run build`; review tracked generated types.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.

## One-time manual verification

- None.

## Acceptance criteria (the Evaluator judges)

- Generated API documentation communicates all approved upload constraints and the applicable error body.
- No upload runtime behavior, authorization, or image normalization changes as a side effect.
- Existing tests and standard project checks pass.

## Optional: Specification changes

None; the current specification is the approved source of the limits.
