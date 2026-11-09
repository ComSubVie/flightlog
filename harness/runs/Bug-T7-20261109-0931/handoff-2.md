## What was done

Revision commit 24254662ecd30ff60e7a01b2a4b7b0526a1e6cbe on main, on top of 685cc5652b431d41cafa339b9b5a680d3250340a (not amended). I removed the name-based `alwaysPresentResponseFields` OpenApiCustomizer, its constant and its two imports from `OpenApiConfiguration`. The `applicableApiErrors` customizer is untouched. Requiredness now comes from a class-level `@Schema(requiredProperties = {...})` on each response record, listing every component: Airfield, Audit, Auth, Battery, Charge, Comment, Flight, Maintenance, Model, Pilot, User, ApiError and the generic `PageResponse<T>`, so every `PageResponse*` schema inherits it. The nullable `types = {"string","null"}` field annotations are kept. I removed the now-redundant field-level `requiredMode = REQUIRED` on `AirfieldResponse` and `AuthResponse`, since the class-level list covers them. Only `backend/src/main` changed, with no tests, fixtures, frontend files or Bug-T8 code touched. `harness/plan.md` and the run directory stay unstaged.

## What was verified

From `backend/`, `./gradlew test checkstyleMain generateOpenApi --rerun-tasks` passed: 31 tests, 0 failures, 0 skipped, including the 5 tests in `OpenApiResponseRequirednessTest`, and checkstyle was clean. The regenerated, git-ignored `contracts/openapi.yaml` is byte-identical to the previous generated copy (`diff` empty), so request schemas and response requiredness are unchanged. From `frontend/`, `npm run api:types` left `schema.d.ts` byte-identical to the committed file, and `npm run typecheck`, `npm test` (8 files, 30 tests) and `npm run build` passed. `git diff --check` was clean. No Markdown was committed.

## What's uncertain

The `requiredProperties` lists use property-name strings, so a renamed or added record component needs the list updated. The retained `everyResponseSchemaRequiresAllOfItsProperties` test guards against that. I left the no-op `expect(true).toBe(true)` in `schema.test.ts` alone, as the verdict called it optional. The edit tools were unavailable in this session, so I edited the files with a Python script through the shell.
