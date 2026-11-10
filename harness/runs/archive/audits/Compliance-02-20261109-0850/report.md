# Compliance-02 run — 2026-11-09 08:50 +01:00

## Result

**Outcome: findings.** All five topics were checked. Findings: 2 (one ticketed, one duplicate); one new follow-up ticket was created. No API, product-specification, or generated-file fixes were made.

## Run metadata

- Check: `Compliance-02` — OpenAPI contract and generated-type compliance.
- Branch: `main`.
- Start revision: `b024bff20bf038c559779484980a4fb66aa0eb0d`.
- Preflight: passed.
- Run folder: `harness/runs/Compliance-02-20261109-0850/`.
- New follow-up: `harness/tickets/Bug-T7.md`.
- Duplicate finding: `harness/tickets/done/Bug-T5.md`.

## Inspected paths

- Source-of-truth specifications: `backend/SPEC.md`, `docs/SPEC.md`.
- Backend source inventory and route/validation/security scan: `backend/src/main/java/com/flightlog/backend/**/*.java`. Detailed source review included the controllers, request/parameter DTOs, response DTOs, `common/web/ProtectedApi.java`, `StandardApiErrors.java`, `PublicApiErrors.java`, `ApiExceptionHandler.java`, `PageParameters.java`, `security/AccessPolicy.java`, and `security/SecurityConfiguration.java`.
- Generated contract: ignored `contracts/openapi.yaml`; generated frontend types: tracked `frontend/src/api/schema.d.ts`.
- Frontend API boundary and consumers: `frontend/src/api/types.ts`, `frontend/src/api/client.ts`, `frontend/src/services/flightlogApi.ts`, and searches under `frontend/src/`.
- Harness state: `harness/plan.md`, `harness/runs/archive/README.md`, `harness/runs/archive/Compliance-02-20261108-1628/report.md`, `harness/tickets/done/Bug-T3.md`, `harness/tickets/done/Bug-T5.md`, and `harness/templates/ticket.md`.

## Topics

1. **OpenAPI generation — passed.** The required `cd backend && ./gradlew generateOpenApi` succeeded (`BUILD SUCCESSFUL in 5s`) and generated ignored `contracts/openapi.yaml`. The file was reviewed but not hand-edited or staged. An initial `./gradlew generateOpenApi` from the repository root failed because the wrapper is in `backend/`; this did not replace or alter the required module invocation.

2. **Generated frontend types — generation passed; no tracked diff.** `cd frontend && npm run api:types` completed with openapi-typescript 7.13.0. `git diff --exit-code -- frontend/src/api/schema.d.ts` returned 0. `contracts/openapi.yaml` is ignored by `.gitignore:8`; no generated output is included in this audit's tracked changes. An initial `npm run api:types` from the repository root failed because `package.json` is in `frontend/`; the correct module invocation succeeded.

3. **Endpoint coverage, method/path, parameters, request/response, authorization, and applicable status/error shape — checked; duplicate finding.** The generated contract has 24 paths and 39 operations; the backend route-annotation scan found 39 mappings. The exact generated operations reviewed were:

   - `GET, PUT /api/pilots/{id}`; `GET, PUT /api/models/{id}`; `GET, PUT, DELETE /api/models/{id}/image`; `PUT /api/maintenance/{id}`.
   - `GET, PUT /api/flights/{id}`; `GET, PUT /api/batteries/{id}`; `GET, PUT /api/airfields/{id}`.
   - `GET, POST /api/{entityType}/{entityId}/comments`; `GET, POST /api/pilots`; `POST /api/pilots/{id}/managers`; `GET, POST /api/models`; `GET, POST /api/models/{modelId}/maintenance`; `GET, POST /api/flights`; `GET, POST /api/batteries`; `POST /api/batteries/{id}/retire`; `GET, POST /api/batteries/{id}/charges`.
   - `POST /api/auth/register`; `POST /api/auth/login`; `GET, POST /api/airfields`; `PATCH /api/users/{id}/role`; `PATCH /api/models/{id}/status`; `GET /api/{entityType}/{entityId}/audit`; `GET /api/users`; `DELETE /api/pilots/{id}/managers/{userId}`.

   Methods, paths, query and path parameters, request/response schemas, media types, operation summaries, bearer security, and operation-specific `404`/`409` declarations were reviewed against the controllers and specifications.

   - **Duplicate finding — inapplicable `403` responses remain.** `@ProtectedApi` applies `@StandardApiErrors` to all protected controllers (`backend/src/main/java/com/flightlog/backend/common/web/ProtectedApi.java:12`), and the shared annotation declares `403` (`StandardApiErrors.java:21`). As a result, generated `GET /api/pilots` includes `403` (`contracts/openapi.yaml:859-908`), although the product specification allows all authenticated roles to read flight-log data (`docs/SPEC.md`, §3) and `PilotService.list` requires only authentication (`backend/src/main/java/com/flightlog/backend/pilot/PilotService.java:50`). This is the same per-operation error applicability defect tracked by the completed `Bug-T5`, so it is recorded as a duplicate rather than reopening/replacing that ticket. No new ticket was created for it.

4. **Requiredness, nullability, formats, enums, numeric bounds, and pagination — checked; finding.** Request schemas and generated types were checked for validation, dates, enums, bounds, pagination, and optional nullable fields. Examples confirmed include zero-based `page`, `1..100` `size`, flat flight-list filter parameters, non-empty unique battery IDs, positive duration/cell count, coordinate limits, image upload descriptions, and password limits in UTF-8 bytes.

   - **Finding — always-present response properties are optional in the contract/types.** `ApiErrorResponse` is built with all five fields (`backend/src/main/java/com/flightlog/backend/common/web/ApiErrorResponse.java:6`, `ApiExceptionHandler.java:52`), but its schema at `contracts/openapi.yaml:2088-2104` has no `required` list; generated TypeScript marks every property optional (`frontend/src/api/schema.d.ts:442-451`). Likewise, response records such as `PilotResponse` are populated with all fields by `PilotResponse.from` (`backend/src/main/java/com/flightlog/backend/pilot/PilotResponse.java:8-11`), but the contract at `contracts/openapi.yaml:2105-2124` does not require them; the generated type at `schema.d.ts:453-461` makes `id`, `name`, and `managerIds` optional. For nullable response values, the schema correctly permits `null`, but does not state that the field is always present. This understates the response contract. **Ticket:** `harness/tickets/Bug-T7.md`.

5. **Frontend API usage — checked.** `frontend/src/api/types.ts` derives API payload types from `components['schemas']`; `FlightFilters` is derived from `paths['/api/flights']['get']['parameters']['query']`. `frontend/src/services/flightlogApi.ts` uses these aliases for requests and response payloads and constructs the contracted endpoint query keys. `http` consumes the generated `ApiErrorResponse` type in `frontend/src/api/client.ts`. No separate duplicated flight filter shape or tracked generated type change was found.

## Findings and follow-up

| Finding | Classification | Follow-up |
| --- | --- | --- |
| Response schemas/types mark always-present DTO properties as optional. | Ticketed | `harness/tickets/Bug-T7.md` |
| `403` is declared for protected operations where authorization failure is not applicable, including `GET /api/pilots`. | Duplicate | `harness/tickets/done/Bug-T5.md` |

No trivial documentation fix was appropriate. No decision-needed item was identified. No backend `test` or `checkstyleMain` task, frontend `typecheck`, `test`, or `build` script, live server, or HTTP runtime check was run or is claimed.

## Commands and results

| Command | Result |
| --- | --- |
| `java harness/gates/preflight.java main` | Exit 0; `OK: preflight clean; backend and frontend toolchains available`. |
| `./gradlew generateOpenApi` (repository root; incorrect directory) | Exit 127; no `./gradlew` at the repository root. |
| `npm run api:types` (repository root; incorrect directory) | Exit 254; no root `package.json`. |
| `cd backend && ./gradlew generateOpenApi` | Exit 0; `BUILD SUCCESSFUL in 5s`. |
| `cd frontend && npm run api:types` | Exit 0; generated `src/api/schema.d.ts` from `../contracts/openapi.yaml`. |
| `git diff --exit-code -- frontend/src/api/schema.d.ts` | Exit 0; tracked generated types unchanged. |
| `git check-ignore -v contracts/openapi.yaml` | `.gitignore:8` confirms generated OpenAPI is ignored. |
| `rg -c '^  /api/' contracts/openapi.yaml` | 24 paths. |
| `rg -c '^    (get\|post\|put\|patch\|delete):' contracts/openapi.yaml` | 39 operations. |
| `rg -n '@(Get\|Post\|Put\|Patch\|Delete)Mapping' backend/src/main/java/com/flightlog/backend \| wc -l` | 39 controller mappings. |
| Route, DTO, error, and frontend usage searches | Reviewed with `rg` across `backend/src/main/java/com/flightlog/backend`, `contracts/openapi.yaml`, and `frontend/src/`; key findings and exact source citations are recorded above. |

The source-search commands included:

```sh
find backend/src/main/java -type f -print | sort
rg -n '@(Get|Post|Put|Patch|Delete)Mapping|@ProtectedApi|@PublicApiErrors|@Operation|@ApiResponse|@ApiResponses' backend/src/main/java/com/flightlog/backend -g '*Controller.java'
rg -n 'class .*Request|record .*Request|@Schema|@NotNull|@NotBlank|@Size|@Min|@Max|@Positive|@DecimalMin|@DecimalMax|@Pattern|@Email|@Valid|@DateTimeFormat' backend/src/main/java/com/flightlog/backend -g '*Request.java' -g '*Parameters.java'
rg -n 'flightlogApi|components\[.schemas.|paths\[' frontend/src --glob '*.{ts,vue}'
```

## Closeout

The ledger records this run as `findings` and indexes new `Bug-T7` as `to-do`. The generated OpenAPI remains ignored; generated frontend types are unchanged. Expected tracked audit changes are `harness/plan.md`, `harness/tickets/Bug-T7.md`, and this report.
