## What was done

Added operation-level frontend type assertions for the pilot list and restricted pilot creation, and an authenticated non-admin HTTP success assertion for `GET /api/pilots`. Committed as `1c2e305bd8c916c6e06ac906c203f84fc7580f16`.

## What was verified

Passed `cd backend && ./gradlew test`, `./gradlew checkstyleMain`, and `./gradlew generateOpenApi`; passed `cd frontend && npm run api:types`, `npm run typecheck`, `npm test` (31 tests), and `npm run build`. Reviewed ignored `contracts/openapi.yaml` and tracked `frontend/src/api/schema.d.ts`; the list operation retains `200`, `400`, and `401` without `403`, and the restricted create operation retains `403` with `ApiErrorResponse`. `git diff --check` and the commit check passed.

## What's uncertain

No unresolved uncertainty. The first typecheck attempt failed because the assertion used string rather than numeric response keys; it was corrected and all frontend checks then passed. An initial backend command from the repository root failed to locate `gradlew`; the required checks were rerun successfully from `backend/`.
