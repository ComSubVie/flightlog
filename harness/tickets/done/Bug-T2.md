# Bug-T2. Represent request validation constraints in OpenAPI

## Intent

Several runtime validation rules are absent or weaker in the generated OpenAPI contract. Consumers can therefore generate types/schema clients that permit inputs the backend rejects or do not communicate documented paging bounds.

## Scope and contract

- Align generated request/path/query constraints with backend annotations and specifications without weakening runtime validation. Review nonblank text fields (`PilotRequest`, `ModelRequest`, `BatteryRequest`, `AirfieldRequest`, `CommentRequest`, and authentication requests), positive integer fields including `FlightRequest.durationSeconds` and `BatteryRequest.cellCount`, and list/query pagination constraints.
- Represent pagination defaults and bounds consistently: page is non-negative; size defaults to 20 and is from 1 through 100.
- Constrain the nested comments/audit `entityType` path parameter to the supported names in `EngagementService.TARGET_NAMES`.
- Regenerate the ignored OpenAPI and tracked frontend types; do not hand-edit `contracts/openapi.yaml`.
- Prerequisites: None.

### Scope-gate allowances

None.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Add or update tests that inspect generated OpenAPI for the nonblank/positive request constraints, page/size defaults and bounds, and supported `entityType` values.
- Retain backend validation tests for accepted boundary values and rejected invalid values; add any missing cases needed to protect the unchanged runtime contract.

Standard project checks:

- Backend API annotation changes: from `backend/`, run `./gradlew test`, `./gradlew checkstyleMain`, and `./gradlew generateOpenApi`; review ignored `contracts/openapi.yaml`.
- From `frontend/`, run `npm run api:types`, `npm run typecheck`, `npm test`, and `npm run build`; review tracked generated types.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.

## One-time manual verification

- None.

## Acceptance criteria (the Evaluator judges)

- Generated OpenAPI communicates the applicable validation and pagination constraints as accurately as the implementation/specifications allow.
- Generated types reflect the updated contract; no runtime validation policy has been weakened or inferred beyond the approved specifications.
- Existing tests and standard project checks pass.

## Optional: Specification changes

None unless a specification inconsistency is discovered; escalate unresolved product behavior rather than inferring it.
