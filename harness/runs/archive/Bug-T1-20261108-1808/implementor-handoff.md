## What was done

Flattened generated `GET /api/flights` query parameters to the eight optional contract keys and formats, derived `FlightFilters` from the generated operation, updated the API wrapper, and added backend contract-generation and frontend query regressions. Runtime filtering, pagination defaults, and response behavior were preserved. Initially committed as `f8c5049fadfdf514083c2c063fb460c88dad1f98`; the identical commit tree was re-created with required ticket/run trailers as `17098f945cc897afec4f8c5de07494df7459e326`.

## What was verified

From `backend/`, `./gradlew test`, `./gradlew checkstyleMain`, and `./gradlew generateOpenApi` passed. From `frontend/`, `npm run typecheck`, `npm test` (23 tests), `npm run build`, and `npm run api:types` passed. Reviewed the ignored `contracts/openapi.yaml` and tracked generated frontend declarations; the OpenAPI YAML remains uncommitted. `git diff --check` passed.

## What's uncertain

An intermediate frontend test run failed because its mock reused a consumed `Response`; the fixture was corrected and all frontend checks passed on rerun. No unresolved behavior questions or out-of-scope changes remain.
