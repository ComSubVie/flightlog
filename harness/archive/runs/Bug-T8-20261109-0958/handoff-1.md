## What was done

Removed blanket `403` documentation and declared it only for the 21 protected operations with concrete role or resource-authorization failure paths. Added durable coverage of all 37 protected operations, generated/reviewed ignored OpenAPI and tracked frontend types, and committed as `f53fb19f2933a44802ab88c79cb7bcd38e23f372`.

## What was verified

Passed `cd backend && ./gradlew test`, `./gradlew checkstyleMain`, and `./gradlew generateOpenApi`; the integration tests verify exact `403` applicability and retain authenticated pilot-list access and denied-request `403` behavior. Passed `cd frontend && npm run api:types`, `npm run typecheck`, `npm test` (30 tests), and `npm run build`. Reviewed generated contract/types and passed `git diff --check`.

## What's uncertain

No remaining uncertainty or out-of-scope issue. Initial backend/frontend commands from the repository root failed due to module working-directory requirements and were rerun successfully from their respective directories.
