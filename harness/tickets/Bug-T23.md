# Bug-T23. Include the battery-import pilot-ID bounds in OpenAPI

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/src/main/java/com/flightlog/backend/battery/BatteryImportController.java",
    "backend/src/test/java/com/flightlog/backend/OpenApiResponseRequirednessTest.java",
    "backend/src/test/java/com/flightlog/backend/BatteryImportApiTest.java",
    "frontend/src/api/schema.test.ts",
    "frontend/src/api/schema.d.ts"
  ],
  "checks": [
    {
      "cwd": "backend",
      "argv": ["./gradlew", "generateOpenApi"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "api:types"]
    }
  ]
}
```

## Intent

The backend specification says battery import takes repeated required `defaultPilotIds` as positive unique pilot IDs and an `assignments` part mapping battery keys to nonempty unique positive pilot ID arrays. The service rejects an empty list, duplicate IDs, or IDs below 1 with `400`. The generated OpenAPI contract describes `defaultPilotIds` as an unconstrained integer array and the `assignments` description does not state the value constraints, so schema consumers can accept requests the backend rejects.

### Source

Source: Compliance-02-20261220-1933, report `## Findings` entry 3, at revision `8bd37eb9b870628dee6d1f245841545f07845fd1`: `backend/SPEC.md:84` states "Both accept multipart `file`, required query `format=json|sqlite`, repeated required `defaultPilotIds` positive unique pilot IDs, and an optional raw JSON multipart `assignments` part mapping a battery key in the file to a nonempty unique positive pilot ID array"; `backend/SPEC.md:145` requires annotations to describe the generated OpenAPI contract completely, including limits; `backend/src/main/java/com/flightlog/backend/battery/BatteryImportController.java:60-61` and `:90-91` annotate `@Schema(description = "Default pilot IDs; repeat for each pilot") @RequestParam("defaultPilotIds") List<Long> defaultPilotIds` without bounds or uniqueness, and `:62-63` and `:92-93` describe `assignments` only as "Optional raw JSON object mapping a battery key to a pilot ID array"; `backend/src/main/java/com/flightlog/backend/battery/BatteryImportPreviewQuery.java:26-27` defines the assignment array message "nonempty array of positive unique integers", `:57-63` enforces nonempty, positive, unique assignment IDs, and `:69-77` enforces at least one unique positive default pilot ID; the regenerated ignored `contracts/openapi.yaml` gives `defaultPilotIds` as `{"type":"array","items":{"type":"integer","format":"int64"}}` with no `minItems`, `uniqueItems`, or item `minimum`; tracked `frontend/src/api/schema.d.ts:3884` and `:3945` type it as `defaultPilotIds: number[]`.

## Scope and contract

- In the generated contract, the required query parameter `defaultPilotIds` on both `POST /api/battery-transfers/preview` and `POST /api/battery-transfers/import` keeps its name, `in: query`, explicit `required: true`, the description `Default pilot IDs; repeat for each pilot`, schema `type: array`, `items.type: integer`, and `items.format: int64`. Its schema adds `minItems: 1` and `uniqueItems: true`, and its items add `minimum: 1`. Keep the existing description text on the parameter, schema, and items. Do not add `maxItems` or `items.maximum`.
- Change the `assignments` multipart part description on both operations to `Optional raw JSON object mapping a battery key in the file to a nonempty array of unique positive pilot IDs`. Keep the part optional, keep `type: string`, and keep the multipart required list as `file` only.
- Preserve runtime validation and behavior for empty, duplicate, non-positive, and valid pilot ID inputs on both preview and import, and keep the standard `400` `ApiErrorResponse` shape without writes for invalid input.
- Do not hand-edit `contracts/openapi.yaml`. From `backend/`, run `./gradlew generateOpenApi` and review the ignored output. From `frontend/`, run `npm run api:types` and review the tracked `frontend/src/api/schema.d.ts` diff; only the two `assignments` description comments may change, with no type or requiredness changes, and a repeat `npm run api:types` must produce no further diff.
- Do not change other battery import request fields, response schemas, authorization, or file parsing. If an unlisted file needs a change, report it instead of editing outside the profile.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T23.md`
- `harness/tickets/done/Bug-T23.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- None. `backend/src/` and `frontend/src/` are within the built-in commit-scope allowlist.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- Extend `OpenApiResponseRequirednessTest.batteryImportSchemasAndOperationsDocumentRequiredContract` in `backend/src/test/java/com/flightlog/backend/OpenApiResponseRequirednessTest.java` to assert for both operations that the `defaultPilotIds` parameter has name `defaultPilotIds`, `in: query`, explicit boolean `required: true`, the description `Default pilot IDs; repeat for each pilot`, and a schema with `type: array`, `minItems: 1`, `uniqueItems: true`, no `maxItems`, `items.type` `integer`, `items.format` `int64`, `items.minimum: 1`, no `items.maximum`, and the existing description on the parameter, schema, and items. Assert with JSON node types and exact values, not substrings of serialized arrays. Also assert for both operations that the `assignments` multipart property has `type: string`, the exact description `Optional raw JSON object mapping a battery key in the file to a nonempty array of unique positive pilot IDs`, and that the multipart required list remains exactly `["file"]`.
- Extend `frontend/src/api/schema.test.ts` in `documents battery import operations, multipart parts, query parameters, and result schemas` to assert both operations' `defaultPilotIds` parameter shape and constraints as above, including the unchanged description and absent maximum. Compile each generated parameter schema with the test's existing `compileGeneratedSchema` validator and assert it accepts a valid positive unique array such as `[1, 2]` and rejects `[]`, `[1, 1]`, `[0]`, and `[-1]`. Assert both operations' `assignments` multipart property has the exact required description and remains optional with `type: string`.
- Extend `BatteryImportApiTest.malformedDocumentsAndMissingParametersReturnBadRequestWithoutWrites` in `backend/src/test/java/com/flightlog/backend/BatteryImportApiTest.java` so both `/api/battery-transfers/preview` and `/api/battery-transfers/import` reject with `400` and `$.status` `400`: empty `defaultPilotIds` (`List.of()` and a blank repeated parameter), duplicate `defaultPilotIds` (the same pilot ID twice), non-positive `defaultPilotIds` (`0` and `-1`), and `assignments` values with an empty array, duplicate IDs, or non-positive IDs (`0` and `-1`). Use a valid file for these requests, give import requests a nonblank preview token, and keep the existing zero battery, charge, and audit count assertions at the end of the test.
- Keep the existing valid-input and neighboring behavior in `BatteryImportApiTest.previewAndMergeJsonBatteriesAndChargesWithDefaultsOverridesAndNoOps`, `BatteryImportApiTest.importsSqliteDocumentsAndPreservesRelationships`, `BatteryImportApiTest.mergeAddsSelectedPilotsWithoutRemovingExistingAssociationsAndIsIdempotent`, `BatteryImportApiTest.pilotAuthorizationDependsOnEverySelectedAndExistingAssociationWhileAdminIsUnrestricted`, and `BatteryImportApiTest.malformedDocumentsAndMissingParametersReturnBadRequestWithoutWrites` passing. These tests cover valid pilot ID and assignment inputs, file parsing, authorization, and unchanged `400` behavior for other invalid inputs; the parsed contract comparison below covers the other request and response schemas.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- Backend API annotation changes: from `backend/`, run `./gradlew generateOpenApi` and review the ignored `contracts/openapi.yaml`; run it before `frontend/src/api/schema.test.ts` because that test reads the generated file. From `frontend/`, run `npm run api:types`, review the tracked `frontend/src/api/schema.d.ts` diff, and repeat `npm run api:types` to confirm it produces no further diff. Do not commit `contracts/openapi.yaml`.
- Generated contract preservation: before changing annotations, run `./gradlew generateOpenApi` from `backend/` at the unchanged backend sources and retain a parsed JSON conversion of `contracts/openapi.yaml` outside tracked paths. After the change, regenerate and compare the two parsed structures, ignoring object key order and preserving array order, without normalizing other values. The only differences must be the added `minItems`, `uniqueItems`, and `items.minimum` constraints in both `defaultPilotIds` parameter schemas and the changed `assignments` property description on both operations. All other paths, operations, parameters, request bodies, responses, security, schemas, descriptions, and requiredness must stay identical.
- Confirm the final changed-path list contains only the five profile paths and no unrelated schema or declaration changes.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.

## One-time manual verification

None.

## Acceptance criteria

- The regenerated OpenAPI contract documents `defaultPilotIds` on both `POST /api/battery-transfers/preview` and `POST /api/battery-transfers/import` as a required query array with `minItems: 1`, `uniqueItems: true`, and `items.minimum: 1`, keeps `type: array`, `items.type: integer`, `items.format: int64`, and the existing description text on the parameter, schema, and items, and adds no `maxItems` or `items.maximum`.
- Both `assignments` multipart part descriptions equal `Optional raw JSON object mapping a battery key in the file to a nonempty array of unique positive pilot IDs`, and the part remains optional with `type: string` and `file` as the only required multipart property.
- Runtime preview and import requests still reject empty, duplicate, and non-positive default and assignment pilot IDs with `400` and no writes, while valid pilot IDs and assignments keep their existing preview and import behavior.
- The tracked `frontend/src/api/schema.d.ts` changes only the two `assignments` description comments, keeps every generated operation type unchanged, and a repeat `npm run api:types` produces no further diff.
- The parsed before/after `contracts/openapi.yaml` comparison differs only by the two `defaultPilotIds` constraint additions and the two `assignments` descriptions; all other operations, schemas, descriptions, requiredness, and security stay identical.
- `./gradlew test`, `./gradlew checkstyleMain`, `./gradlew generateOpenApi`, `npm run api:types`, `npm run typecheck`, `npm test`, and `npm run build` pass.

## Optional: Specification changes

None.
