# Bug-T7 Evaluator Verdict 1

**Verdict: REVISE**

All the checks pass and the generated contract output is correct. The problem is how requiredness is produced. A global rule based on schema names marks every field required. The project's approved rules say response requiredness must come from annotations on the backend code. This needs a narrow rework. The generated output and frontend types should come out the same.

## Checks I re-ran

Clean tree at `685cc56`. The only other uncommitted files are the Orchestrator's `harness/plan.md` and the run directory.

| Check | Result |
| --- | --- |
| `./gradlew test checkstyleMain generateOpenApi --rerun-tasks` (from `backend/`) | Build passed. 31 tests, 0 failures, 0 errors, 0 skipped. `OpenApiResponseRequirednessTest` ran 5 tests and all passed. Checkstyle reported no problems. `contracts/openapi.yaml` was regenerated, and git still ignores it. |
| `npm run api:types` | Passed. The regenerated `frontend/src/api/schema.d.ts` is identical to the committed file. |
| `npm run typecheck` (`vue-tsc --noEmit`) | Passed. `tsconfig` includes `src/**/*.ts`, so the type assertions in `schema.test.ts` are actually checked. |
| `npm test` | 8 files and 30 tests, all passed, including the 4 tests in `src/api/schema.test.ts`. |
| `npm run build` | Passed. |
| `git diff --check 685cc56^ 685cc56` | Clean. |
| Commit scope | The commit changes 6 files, the same list as `changed-paths-1.txt`. No allowances were used. |

To confirm the TypeScript assertions can fail, I compiled a scratch file in `/tmp` against the frontend's TypeScript. The `OptionalKeys` assertion was satisfied for the new type shape (`{id: number; description: string | null}`). It failed to compile for the old shape (`{id?: number; description?: string | null}`), so it would catch a regression.

## What I checked in the generated contract

- **Every response schema has all its fields required.** That covers all 22 `*Response` and `PageResponse*` schemas in the regenerated `contracts/openapi.yaml`, including `ApiErrorResponse` (5 of 5 fields), `PilotResponse` (5 of 5) and `PageResponsePilotResponse` (5 of 5).
- **Nullable fields are still nullable.** These keep `["string","null"]`:
  - `PilotResponse.description` and `PilotResponse.registration`
  - `ModelResponse.buildDate`
  - `FlightResponse.event`
- **Request requiredness is unchanged:**
  - `PilotRequest`: 1 of 3 fields required.
  - `ModelRequest`: `buildDate` is optional.
  - `FlightRequest`: `event` is optional.
  - `RegisterRequest`: `role` is optional.
  - Every other request has all its fields required.
- **The TypeScript diff only removes `?:` markers.** The commit removes 113 lines and adds 113. Each removed line, with `?:` changed to `:`, equals the matching added line. The changes fall only inside the 22 response schemas.
- **Required matches what the backend actually sends.** There is no Jackson setting that drops null fields (no `@JsonInclude` or `default-property-inclusion` anywhere in `src/main`). The existing tests in `FlightLogApiIntegrationTest` (lines 394–425) read `$.description`, `$.registration`, `$.buildDate` and `$.event` as JSON paths. Those reads would fail if the fields were missing, so null fields really are sent. The database columns behind the non-nullable response fields are all `nullable = false` or assigned explicitly. All of `ApiErrorResponse`'s fields are present both from `ApiExceptionHandler` and from the hand-written JSON in `SecurityConfiguration.writeError`.
- **Every endpoint's response is covered.** Every controller returns a `*Response`, `PageResponse<*Response>`, `Void`, or `byte[]`. There are no response types without the `Response` suffix and no nested object types.
- **Runtime behaviour is unchanged.** The only production change is the OpenAPI customizer bean, which affects only `/v3/api-docs`.
- **Bug-T8 is unaffected.** The existing `applicableApiErrors` customizer is untouched.

## Reasons to revise

1. **Response requiredness comes from schema names, not from annotations.** The commit adds `alwaysPresentResponseFields`, which marks every property of any schema whose name ends in `Response` as required. Several approved documents say annotations are the source of the contract:
   - `backend/SPEC.md:64`: "Request, response, validation, and security annotations must describe the generated OpenAPI contract completely, including requiredness, nullability…"
   - `CLAUDE.md`: changes to response models "must update the backend annotations and regenerate the contract".
   - `backend/DEV-GUIDELINES.md:23`: response annotations are the source for `contracts/openapi.yaml`.

   The repository already follows this:
   - `AirfieldResponse` and `AuthResponse` mark fields with `@Schema(requiredMode = REQUIRED)`. Those annotations are now redundant, so two mechanisms do the same job.
   - The existing `applicableApiErrors` customizer is driven by annotations (`errors()` on `@SuccessfulResponse` and its siblings), not by names.

   The name rule also replaces the ticket's per-DTO review of what is actually sent with a blanket rule. Any future response DTO with a field that can be missing would be silently marked required.

   **Fix:**
   - Remove the `OpenApiCustomizer` and its imports.
   - Declare requiredness on each response record, either with per-field `@Schema(requiredMode = Schema.RequiredMode.REQUIRED)` or with a class-level `@Schema(requiredProperties = {...})`.
   - Annotate the generic `PageResponse` record so every `PageResponse*` schema gets it.
   - Keep the existing `types = {"string","null"}` annotations on the nullable fields.
   - Regenerate, and confirm `contracts/openapi.yaml` and `schema.d.ts` come out the same as now. The tracked `schema.d.ts` diff should stay as it is.

2. **Keep the tests; one of them becomes useful after the fix.** `everyResponseSchemaRequiresAllOfItsProperties` currently just restates the customizer's rule. Once requiredness comes from annotations, the same test becomes a real check that no response field is missing an annotation, so keep it. Keep the `ApiErrorResponse`, `PilotResponse`, pagination and request-requiredness tests unchanged. Keep the frontend `schema.test.ts` and the `flightRules.test.ts` fixture updates as they are.

## Minor (optional)

- `schema.test.ts` ends with `expect(true).toBe(true)`, which does nothing. It can be removed; the type assertions are checked by `vue-tsc`.

## Outside this ticket

- No product decisions needed. I found no problems outside this ticket that need action. I made no edits and no commits; the repository is in the same state as before my checks.
