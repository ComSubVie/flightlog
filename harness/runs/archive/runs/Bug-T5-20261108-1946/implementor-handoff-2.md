## What was done

Committed `235fd67` (`Document applicable persistence conflict responses`). Added the applicable `409` response with `ApiErrorResponse` to `PUT /api/models/{id}/image` and manager assignment, updated generated-contract assertions, and regenerated tracked frontend types. The manager-assignment path can hit the join table’s composite key on concurrent duplicate assignment. Changed paths: `backend/src/main/java/com/flightlog/backend/model/ModelImageController.java`, `backend/src/main/java/com/flightlog/backend/pilot/PilotManagerController.java`, `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java`, and `frontend/src/api/schema.d.ts`. The regenerated ignored `contracts/openapi.yaml` was reviewed and not committed. Other audited conflict-capable writes already document 409.

## What was verified

Passed `backend/`: `./gradlew test` was UP-TO-DATE, then `./gradlew test --rerun-tasks` passed; `./gradlew checkstyleMain` and `./gradlew generateOpenApi` passed. Passed `frontend/`: `npm run api:types`, `npm run typecheck`, `npm test` (23 tests), and `npm run build`. Reviewed both regenerated `409` responses and their `ApiErrorResponse` schemas, plus the two-operation generated type additions; `git diff --check` passed.

## What's uncertain

The concurrent first-upload and duplicate manager-assignment races were not forced through HTTP tests; their responses are based on their persistence keys and the global `DataIntegrityViolationException`-to-409 handler. No runtime, authentication, security, or authorization behavior was changed.
