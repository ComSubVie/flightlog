## What was done

Documented the required multipart file's JPEG/PNG format, 5 MiB maximum size, 4096-pixel per-side limit, and 16-megapixel source limit in the `PUT /api/models/{id}/image` OpenAPI operation. Added a durable generated-OpenAPI assertion for these constraints and the 400 `ApiErrorResponse`; retained all existing public HTTP upload validation coverage. Regenerated the tracked frontend declarations. Commit: `d952f41698bdba55fac8ca700a990ee7f372d4e7`. Changed paths: `backend/src/main/java/com/flightlog/backend/model/ModelImageController.java`, `backend/src/test/java/com/flightlog/backend/ModelTypeAndImageApiTest.java`, and `frontend/src/api/schema.d.ts`.

## What was verified

From `backend/`: `./gradlew test` — PASS; `./gradlew checkstyleMain` — PASS; `./gradlew generateOpenApi` — PASS. Inspected ignored `contracts/openapi.yaml`: the PUT operation description states all four limits, multipart `file` remains required binary, and its 400 response references `#/components/schemas/ApiErrorResponse`. The generated YAML remains ignored and uncommitted. From `frontend/`: `npm run api:types` — PASS; `npm run typecheck` — PASS; `npm test` — PASS (6 files, 23 tests); `npm run build` — PASS. Reviewed tracked type diff: only the upload operation's generated documentation comment changed; no type shape changed. `git diff --check` — PASS. The commit contains only the three implementation paths above.

## What's uncertain

No unresolved limitations. Upload acceptance, normalization, storage, authorization, and HTTP behavior were not changed; existing public HTTP coverage for accepted formats, corrupt/unsupported and oversized files, dimension/pixel limits, normalization, and authorization remains intact. Bug-T5, the password issue, and generated YAML editing were left alone. The pre-existing `harness/plan.md` in-progress update and Orchestrator run evidence (`run-log.md` and `heartbeat`) were preserved and excluded from the commit.
