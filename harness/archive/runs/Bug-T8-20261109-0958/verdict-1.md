# Evaluator verdict 1: revise

The generated contract is correct on review, but two ticket-required HTTP/type assertions are missing:

1. Add durable frontend operation-level type assertions showing that `GET /api/pilots` has no `403`, a representative restricted operation retains `403` as `ApiErrorResponse`, and relevant success and request types remain correct.
2. Add a successful `GET /api/pilots` assertion using a non-admin authenticated caller. The existing successful paginated-list assertion uses an admin token; the pilot-token request uses invalid pagination and expects `400`.

The Evaluator reviewed all 37 protected operations: 21 declare `403` with `ApiErrorResponse` and map to a concrete role or resource rule; 16 omit it. `GET /api/pilots` declares `200`, `400`, and `401`. Other response statuses, request and success schemas were unchanged on review; the frontend type diff removes only 16 `403` blocks. Existing denied role and resource HTTP tests retain `403`. No out-of-scope findings or unresolved decisions were reported.

Checks passed: backend `./gradlew test` (also forced with `--rerun-tasks` after an up-to-date result), `./gradlew checkstyleMain`, `./gradlew generateOpenApi`; frontend `npm run api:types`, `npm run typecheck`, `npm test` (30 tests), `npm run build`; and `git diff --check` on the implementation commit. The ignored contract and generated tracked types were reviewed. No implementation Markdown was changed. An optional PyYAML probe failed because the module was unavailable; the Evaluator used Ruby's YAML parser instead.
