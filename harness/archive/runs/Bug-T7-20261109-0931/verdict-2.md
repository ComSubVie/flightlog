# Bug-T7 Evaluator Verdict 2

**Verdict: PASS**

The revision fixes the problem from verdict 1. Response requiredness now comes from a class-level `@Schema(requiredProperties = {...})` annotation on each response record. The name-based `OpenApiCustomizer` is gone. The generated contract is byte-identical to the one the original deliverable produced. Every check passed when I re-ran it myself.

## Checks I re-ran

| Check | Result |
| --- | --- |
| `./gradlew test checkstyleMain generateOpenApi --rerun-tasks` (from `backend/`) | Build passed. 31 tests ran with 0 failures, 0 errors and 0 skipped. That includes all 5 tests in `OpenApiResponseRequirednessTest` and all 11 in `FlightLogApiIntegrationTest`. Checkstyle reported no problems. `contracts/openapi.yaml` was regenerated, and git still ignores it (`.gitignore:8`). |
| `npm run api:types` | Passed. The regenerated `frontend/src/api/schema.d.ts` is identical to the committed file. |
| `npm run typecheck` | Passed (exit 0). |
| `npm test` | 8 files and 30 tests, all passed, including the 4 in `src/api/schema.test.ts` and the 2 in `flightRules.test.ts`. |
| `npm run build` | Passed. |
| `git diff --check 5431263 24254662` | Clean. |
| Revision scope | The 14 changed paths match `changed-paths-2.txt` exactly. All are under `backend/src/main`. No Markdown is committed. |
| Working tree afterwards | Only the Orchestrator's `harness/plan.md` and the run directory are uncommitted. I removed my temporary files in `/tmp`. |

## Judgement against the ticket and approved specifications

- **Requiredness now comes from annotations.**
  - `OpenApiConfiguration` loses the customizer, its constant and its imports. Overall it is unchanged from the base commit `5431263`, and `applicableApiErrors` is untouched.
  - Each of the 12 concrete response records plus the generic `PageResponse<T>` declares `requiredProperties`. I checked each list against its record's components and they match.
  - The redundant field-level `requiredMode` on `AirfieldResponse` and `AuthResponse` has been removed.
  - This meets `backend/SPEC.md:64`, `backend/DEV-GUIDELINES.md:23` and the annotation rule in `CLAUDE.md`.
- **Generated contract.** I exported the base commit `5431263` and the original commit `685cc56` into `/tmp` and generated a contract from each.
  - The revision's contract is byte-identical to `685cc56`'s.
  - Compared with the base, the same 35 schemas exist and the `paths` section is identical, so the operation-level documentation of applicable responses (Bug-T8's area) is unchanged.
  - Only the `required` lists differ; nothing else in any schema changed.
  - All 22 response and `PageResponse*` schemas require all of their properties. Examples: `ApiErrorResponse` 5 of 5, `PilotResponse` 5 of 5, `PageResponsePilotResponse` 5 of 5.
- **Nullable fields stay nullable while required.** These keep `["string","null"]`: `PilotResponse.description` and `.registration`, `ModelResponse.buildDate`, and `FlightResponse.event`.
- **Request requiredness is unchanged.** All 13 request schemas have the same `required` lists as the base. That includes the partial ones: `PilotRequest` (1 of 3), `ModelRequest` (4 of 5), `FlightRequest` (6 of 7) and `RegisterRequest` (2 of 3).
- **Required matches what the backend actually sends.**
  - Nothing in `src/main` stops null fields from being written to the JSON: there is no `@JsonInclude`, no `default-property-inclusion` and no `@JsonIgnore`.
  - Every response field not declared nullable is filled from a `nullable = false` column, a constant, or a non-null fallback (for example, `AircraftModel.getType()` returns `OTHER` when the type is missing).
  - Both places that produce `ApiErrorResponse` always send all 5 fields: `ApiExceptionHandler` and `SecurityConfiguration.writeError`.
- **Runtime and request behaviour is unchanged.** The only production change is schema annotations. No mappers, entities, controllers, security code or Jackson settings changed.
- **Generated TypeScript.** Overall, the `schema.d.ts` diff removes 113 lines and adds 113. Each removed line, with `?:` changed to `:`, is identical to the matching added line, and no added line still contains `?:`.
- **The tests do their job.**
  - The backend test `OpenApiResponseRequirednessTest` covers `ApiErrorResponse`, the nullable `PilotResponse`, a paginated response, every `*Response` schema, and request requiredness. The integration test assertion was also updated.
  - The frontend `schema.test.ts` asserts that response fields are not optional, that nullable fields have `string | null`, and that request fields keep their optionality.
  - To confirm the backend tests can fail, I ran a scratch copy of the revision with the `PageResponse` annotation removed and `role` dropped from `UserResponse`'s list. `paginatedResponsesRequirePagingFields` and `everyResponseSchemaRequiresAllOfItsProperties` both failed, so these tests now really check that every response field is annotated.

## Minor (optional, not required)

- `schema.test.ts` still ends with the no-op `expect(true).toBe(true)`. It is harmless.
- The `requiredProperties` lists use field names as strings, so adding or renaming a field means updating the list by hand. `everyResponseSchemaRequiresAllOfItsProperties` catches it if that is forgotten.

## Outside this ticket

- No product decisions are needed, and I found nothing else that needs action. Bug-T8 is unaffected: the error-documentation code is untouched and every endpoint's documentation in the contract is the same as before.
- I made no edits and no commits.
