# Bug-T5 independent evaluator verdict

## Verdict: REVISE

The implementation is on the requested branch and passes the rerun checks, but one protected write operation still has a concrete 409 path that is omitted from its generated contract.

## Repository and scope

- Current branch: `main`; HEAD is `3693a537fe5235e2a85bf880dead98873d58d032`.
- The committed change is the HEAD commit. Its changed paths match the Implementor path inventory and are confined to protected controller/API annotation configuration, response annotations, the contract integration test, and generated frontend API types.
- The working tree has no staged changes. The only other working-tree items are Orchestrator artifacts (`harness/plan.md` and the run directory). The generated `contracts/openapi.yaml` is ignored, was regenerated, and is not a tracked or committed change.

## Independently rerun checks

- From `backend/`, `./gradlew test` succeeded, but Gradle reported the test task `UP-TO-DATE`. I forced execution with `./gradlew test --rerun-tasks`; it succeeded with 20 tests: 11 in `FlightLogApiIntegrationTest` and 9 in `ModelTypeAndImageApiTest`, zero failures, errors, or skips.
- From `backend/`, `./gradlew checkstyleMain` passed.
- From `backend/`, `./gradlew generateOpenApi` passed and generated `contracts/openapi.yaml`.
- From `frontend/`, `npm run api:types` passed; `npm run typecheck` passed; `npm test` passed (6 files, 23 tests); and `npm run build` passed.
- `git diff --check` passed. No Markdown files were changed by the implementation.

## Contract and behavior review

I parsed and reviewed the regenerated OpenAPI responses across the operations. Protected collection reads no longer claim 404/409; identified-resource and nested operations retain 404 where applicable; explicit conflict paths retain 409. Every documented 400/401/403/404/409 API error inspected references `ApiErrorResponse`. The generated-contract test checks exact response sets and error-schema references for a protected read, write, image read/upload, collection read, and a conflict-capable charge operation. Existing public HTTP tests remain in place; the executed suite covers authorization failures (including image upload/retrieval), 404s, validation errors, charge/flight conflicts, and the last-admin conflict.

The tracked generated-type diff contains no additions and only removes 39 response blocks (8 404 and 31 409). After regeneration, `frontend/src/api/schema.d.ts` exactly matches the committed version. The implementation changes API documentation/customization and annotations, not service logic, request handling, authentication, or authorization; the existing actual HTTP error and authorization assertions pass.

## Required correction

`PUT /api/models/{id}/image` is currently annotated with only `errors = {404}` (`ModelImageController.upload`). Its service first looks for an image and, when none exists, inserts `new ModelImage(model, normalized)` (`ModelImageService.upload`). `ModelImage.model_id` has a database unique constraint (`ModelImage.java`). Concurrent first-time uploads for the same model can therefore raise `DataIntegrityViolationException`; the unchanged global `ApiExceptionHandler` maps that exception to HTTP 409. The generated operation currently omits 409, and the new generated-contract assertion explicitly expects the upload response set to omit it. This is an operation-specific persistence conflict path, not a blanket claim that all protected operations conflict.

Keep runtime handling unchanged, document 409 with the `ApiErrorResponse` schema for this upload operation, update the durable generated-contract assertion to require it, then regenerate and review the ignored OpenAPI and tracked frontend types and rerun the applicable checks. Also audit remaining writes for concrete persistence-constraint paths handled by the global 409 handler before deciding their operation-level declarations; do not restore blanket 409s.

## Limits

I did not induce a concurrent persistence-constraint failure over HTTP; the omitted response is identified from the upload service path, unique database constraint, and generic exception handler. No other runtime or authorization regression was observed in the changed code or rerun tests.
