# Compliance-02. OpenAPI contract and generated-type compliance

## Purpose

The backend annotations generate the OpenAPI contract, which in turn generates tracked frontend API types. This check catches drift between documented API behavior, backend annotations, the generated contract, and frontend consumers.

## Inspect

- `backend/SPEC.md` and API rules in `docs/SPEC.md`.
- `backend/src/main/java/` request/response DTOs, controllers, validation and security annotations, plus the shared API error mapping.
- `contracts/openapi.yaml` after regeneration.
- Tracked `frontend/src/api/schema.d.ts` and API clients under `frontend/src/`.

The approved specifications define product behavior; backend annotations define the generated schema, which must agree with both.

## Topics to check

1. From `backend/`, `./gradlew generateOpenApi` succeeds; do not hand-edit or commit the ignored `contracts/openapi.yaml`.
2. From `frontend/`, `npm run api:types` regenerates the tracked types; review and retain any resulting source diff.
3. Every documented endpoint's method, path, parameters, request, response, validation, authorization, and applicable status/error shape is represented consistently; every operation in the contract is documented. An operation counts as documented when an approved specification names its method and path literally or describes the same route in prose, and the report records the prose statement and its location for each such operation.
4. Requiredness, nullability, formats, enums, numeric bounds, collection pagination, string patterns and their matching semantics, and array item constraints such as minimum length, uniqueness, and item bounds agree across DTOs, specifications, OpenAPI, and generated types.
5. Frontend API calls use contracted operations and generated types rather than duplicating request/response shapes.

## Finding and fix rules

- A generated contract/type mismatch or a documented operation gap is a finding. Confirm actual annotation and generator output before reporting it.
- The Auditor may fix only a clear documentation omission. API, validation, or authorization changes require a ticket. Unsettled product behavior is `decision needed`; do not infer a policy from implementation alone.

## Commands and verification

- From `backend/`: `./gradlew generateOpenApi`.
- From `frontend/`: `npm run api:types`.
- Record generated OpenAPI as temporary/ignored output and review it; never hand-edit or commit it. Check and report changes to tracked generated types.
- For a documentation-only audit, do not claim backend or frontend tests ran unless you ran them.

## Report requirements

For each topic, identify the exact endpoint/schema or generated type reviewed. Separate generation results from source-of-truth judgments and record any tracked type changes.

## Cadence

Run after backend API changes and at least monthly.
