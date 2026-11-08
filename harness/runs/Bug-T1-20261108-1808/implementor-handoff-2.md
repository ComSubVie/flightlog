## What was done

Added exact per-parameter assertions that all eight flight-list parameters have `in == "query"` and `required == false`, preserving the existing contract checks. Initially committed as `ac21d5ee2e690cd85dc780516825d60ee21bd7dc`; the identical commit tree was re-created with required ticket/run trailers as `3973749e627bb46d6433a57a2feee60546659272`.

## What was verified

From `backend/`, `./gradlew test checkstyleMain generateOpenApi` passed. From `frontend/`, `npm run typecheck`, `npm test` (23 tests), `npm run build`, and `npm run api:types` passed. Reviewed ignored `contracts/openapi.yaml`: it contains the eight optional query parameters and expected formats, with no `filters` parameter. API type regeneration left tracked `frontend/src/api/schema.d.ts` unchanged. `git diff --check HEAD^ HEAD` passed.

## What's uncertain

No unresolved uncertainty. No runtime behavior, frontend code, generated declarations, or orchestrator plan/run-log/gate artifacts were changed.
