## What was done
Replaced airfield free-text location with required numeric latitude/longitude across the entity and API, forms, list/detail views, and generated artifacts. Added backend and frontend tests. Commit: `d22703cad98c6173ce6a7ffe15385bc0728dd270`.

## What was verified
- `./gradlew generateOpenApi` and `npm run api:types` passed; generated request and response types require both coordinates, with the correct bounds on requests.
- Backend integration test passed; full `./gradlew test` and `./gradlew checkstyleMain` passed.
- Focused airfield UI tests passed. `npm run typecheck`, all frontend tests (3 files, 6 tests), and `npm run build` passed.
- `git diff --check` passed.

## What's uncertain
None about the ticket behavior. Pre-existing `harness/plan.md` and `harness/runs/**` changes remain uncommitted.
