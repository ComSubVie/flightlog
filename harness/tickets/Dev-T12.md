# Dev-T12. Remove redundant nonblank size minima

## Intent

Simplify request validation without changing product policy or the public API. The six affected strings already have `@NotBlank`; their additional `@Size(min = 1)` is redundant for acceptance, while their maximum lengths remain meaningful.

## Scope and contract

- On `PilotRequest.name`, `ModelRequest.name`, `ModelUpdateRequest.name`, `BatteryRequest.name`, `AirfieldRequest.name`, and `CommentRequest.text`, remove only the redundant minimum from `@Size`, retaining the existing `@NotBlank` and `@Size(max = ...)`: 120 for each name and 2000 for comment text. Do not add a duplicate `@NotBlank`.
- Keep the existing explicit `@Schema(minLength = 1, pattern = RequestSchemas.NONBLANK)` hints, including Airfield's explicit maximum, unless a behavior-equivalent adjustment is proven to produce the same generated schema. Do not change global OpenAPI generation. Preserve all six request component schemas, including requiredness, types, minimum, maximum, nonblank patterns, and other property and component semantics.
- Preserve request acceptance and rejection, success statuses and response values, and the existing `400` validation error shape and affected field entry. The shared handler selects one message per field when multiple constraints fail; do not require an exact duplicate list of constraint messages or freeze an incidental choice of message for empty strings.
- Affected public mutations are `POST /api/pilots`, `PUT /api/pilots/{id}`, `POST /api/models`, `PUT /api/models/{id}`, `POST /api/batteries`, `PUT /api/batteries/{id}`, `POST /api/airfields`, `PUT /api/airfields/{id}`, and `POST /api/{entityType}/{entityId}/comments`. Model create and update use distinct request models. Preserve all supported comment targets.
- Registration username's minimum 3 and password's minimum 8, numeric `@Min(1)`, nullable optional strings, authorization, other validations, and unrelated changes are out of scope. Changing annotations does not authorize changing product policies. No service-test duplication is required where public tests already cover the contract.
- Regenerate and review the ignored OpenAPI and tracked frontend declarations; never hand-edit or commit `contracts/openapi.yaml`. Generated declarations must remain consistent with the preserved contract; commit a generated declaration only if regeneration actually changes it and the diff is justified within scope.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T12.md`
- `harness/tickets/done/Dev-T12.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- None. The affected backend source and tests and tracked frontend declaration are under the built-in scope.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Extend `FlightLogApiIntegrationTest.publicHttpPreservesNonblankPositiveAndPaginationBoundaries` or equivalent public HTTP tests with a named nonblank boundary scenario covering every mutation listed above. With authorized callers, existing targets and all other request fields valid, vary only the target field: missing, null, empty, whitespace-only including a Java whitespace example, and max + 1 must return `400` with `status`, the standard validation error shape and the correct `fieldErrors.name` or `fieldErrors.text` entry; one-character and representative nonblank values and exactly max characters must return `201` for creates/comments and `200` for updates with the submitted field in the response. Exercise the distinct model update body, and retain the existing comment coverage for all supported entity types. Avoid expecting a particular duplicate-constraint message.
- Extend `FlightLogApiIntegrationTest.generatedOpenApiDescribesRequestValidationAndEveryPagedOperation` or an equivalent generated `/v3/api-docs` test to name all six models, including `ModelUpdateRequest`, and assert each target field is required, a non-null string, has exactly `minLength: 1`, the applicable `maxLength`, and the existing nonblank pattern. Assert the pattern rejects empty and Java-whitespace-only examples and accepts representative nonblank examples. Preserve the remaining schema semantics through the baseline comparison below.
- Retain the named `publicHttpPreservesAuthenticationTextBoundaries` control: registration rejects username length 2 and password length 7 while accepting their respective minima. Retain the positive numeric boundary control in `publicHttpPreservesNonblankPositiveAndPaginationBoundaries` and nullable optional-string coverage: an optional field such as pilot description remains optional and accepts null and a valid string while still rejecting an over-maximum value. These controls demonstrate that the excluded policies did not become part of the cleanup.
- Review the six request declarations for exactly one existing `@NotBlank` and the specified max-only `@Size`; verify no unrelated production validation or generator changes. Existing public tests may be extended instead of duplicated.

Baseline and generation comparison:

- Before changing production annotations, prepare the capture helper and tests, then capture parsed `components.schemas` subtrees for the six named models from the public MockMvc `GET /v3/api-docs` under the same test configuration used after the change. Use the same test invocation, request URI and origin, profiles, environment, dependencies and fixtures for both captures; only the six production annotation minima vary. Store per-run snapshots outside implementation-commit paths, for example in the active run folder. The existing integration test uses this endpoint; a temporary capture helper may be used for both captures.
- Compare each complete parsed target component before and after, ignoring object key order but preserving array order and every value; no field normalization or exclusions. This covers the full required lists and all properties, not just the six text properties. Report any difference rather than silently accepting it. The Gradle generator selects a random port, so do not compare unrelated origin-dependent document fields or assume a shared fixed port.
- Run the standard generator and frontend type generator before the annotation changes and again afterward under the same configuration. Review the six generated YAML components against the captured baseline; verify the generated frontend declaration is consistent and compare its pre/post output. Investigate unexpected changes rather than hand-editing generated output or broadening scope.

Standard project checks:

- From `backend/`, run `./gradlew test`, `./gradlew checkstyleMain`, and `./gradlew generateOpenApi`; review the ignored `contracts/openapi.yaml`.
- From `frontend/`, run `npm run api:types`, review the tracked `src/api/schema.d.ts` diff, then run `npm run typecheck`, `npm test`, and `npm run build`.

## One-time manual verification

- None.

## Acceptance criteria (the Evaluator judges)

- Exactly the six specified request fields retain `@NotBlank` and their existing maxima with redundant `@Size` minima removed; no other validation or product policy changes.
- The named public boundary scenarios pass for every affected mutation, including both model operations and all supported comment targets, preserving the specified success and field-error contract. The registration, numeric and optional-string controls pass.
- All six generated request components match their pre-change parsed baselines and the durable schema assertions, including `ModelUpdateRequest`; regenerated tracked frontend types remain consistent. No ignored OpenAPI artifact is committed.
- The applicable backend and frontend project checks pass.
