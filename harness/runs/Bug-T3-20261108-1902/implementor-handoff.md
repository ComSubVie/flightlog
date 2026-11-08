## What was done

Implemented Bug-T3 and committed as `169f11ec54f26207ec8f293e31d9f20794aff96b` on `main`. OpenAPI and generated TypeScript now keep nullable fields optional while permitting `null`: pilot description/registration, model build date, flight event, and the optional registration role. Added generated-contract assertions and public HTTP null request/response regressions; runtime behavior is unchanged.

## What was verified

- From `backend/`: `./gradlew test` — passed; `./gradlew checkstyleMain` — passed; `./gradlew generateOpenApi` — passed.
- From `frontend/`: `npm run api:types` — passed; `npm run typecheck` — passed; `npm test` — passed (6 files, 23 tests); `npm run build` — passed.
- Reviewed the regenerated ignored `contracts/openapi.yaml`: nullable fields use JSON Schema types including `"null"` and remain absent from `required`. Reviewed tracked `frontend/src/api/schema.d.ts`: corresponding fields remain `?` and now include `| null`. The OpenAPI file was not staged or committed.
- Reviewed staged paths and `git diff --cached --check`; the commit contains only the nine application, test, and generated-type files. Orchestrator’s `harness/plan.md` and run evidence remain unstaged and untouched.

## What's uncertain

No unresolved implementation uncertainty. Bug-T4, Bug-T5, and the known password issue were left out of scope. An initial test run exposed that `@Schema(nullable = true)` did not generate nullability here; it was replaced with OpenAPI 3.1 nullable type declarations, and the final backend test run passed.
