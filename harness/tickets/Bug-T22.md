# Bug-T22. Constrain the flight-import preview mode to merge or replace

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/src/main/java/com/flightlog/backend/flight/FlightImportPreviewResponse.java",
    "backend/src/test/java/com/flightlog/backend/FlightImportApiTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java",
    "frontend/src/api/schema.d.ts",
    "frontend/src/api/schema.test.ts"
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

A flight-import preview returns only the validated request mode, `merge` or `replace`. The generated `FlightImportPreviewResponse.mode` property is an unconstrained string, so the tracked frontend declaration types it as `string` and the contract does not describe the closed mode values. The request query parameter already documents the `merge` and `replace` enum and the service rejects other values with `400`.

### Source

Source: Compliance-02-20261220-1933, report `## Findings` entry 2, at revision `8bd37eb9b870628dee6d1f245841545f07845fd1`: `backend/src/main/java/com/flightlog/backend/flight/FlightImportPreviewResponse.java:6` declares `public record FlightImportPreviewResponse(String previewToken, String mode,` without an enum annotation and `:10` defaults the short constructor to `"merge"`; `backend/src/main/java/com/flightlog/backend/flight/FlightImportService.java:37` calls `requireMode(request.mode())`, `:42` returns `request.mode()`, and `:126-128` reject any value other than merge or replace with `400`; `backend/SPEC.md:92` states "Support `merge` and explicit `replace`." and `backend/SPEC.md:94` states "Preview returns `mode`, explicit `scope`, and exact create/update/no-op/remove counts"; `backend/SPEC.md:145` requires annotations to describe the generated OpenAPI contract completely; tracked `frontend/src/api/schema.d.ts:1165` types `mode: string;`; `frontend/SPEC.md:7` requires API request and response types to come from the tracked generated declarations; the regenerated ignored `contracts/openapi.yaml` gives `FlightImportPreviewResponse.properties.mode` as `type: string` with no `enum`.

## Scope and contract

- In the generated contract, `FlightImportPreviewResponse.mode` remains a required non-null string with the explicit enum values `merge` and `replace`. Keep `type: string`, keep the property in the required set, and do not add `default`, `format`, or `null` to the enum.
- Regenerate the ignored contract with `./gradlew generateOpenApi` from `backend/` and review the result. Do not hand-edit or commit `contracts/openapi.yaml`.
- Change the tracked generated declaration so `FlightImportPreviewResponse['mode']` is `'merge' | 'replace'`. Regenerate it with `npm run api:types` from `frontend/`, review the tracked diff, and confirm a repeat generation produces no further change.
- Preserve the preview response behavior, including the merge default constructor, the nullable `scope`, the preview token, the flight counts, and the `400` rejection of unsupported modes without writes.
- Do not change other operations, schemas, or frontend component behavior. The narrowed type is compatible with the existing frontend mode comparisons; if an unlisted file needs a type change, report it instead of editing outside the profile.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T22.md`
- `harness/tickets/done/Bug-T22.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- None. `backend/src/` and `frontend/src/` are within the built-in commit-scope allowlist.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- Extend the generated-OpenAPI assertions in `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java` to verify that `FlightImportPreviewResponse.mode` stays in the schema's exact required property set, has `type: string`, has an `enum` whose exact value set is `merge` and `replace` with no `null`, and has no `default` or `format`. Compare the enum values structurally, not as a substring of serialized output.
- Extend the flight-import preview regression in `frontend/src/api/schema.test.ts` to assert `FlightImportPreviewResponse['mode']` has the type `'merge' | 'replace'`. Keep validation of a merge response with `scope: null` and a replace response with a valid scope object against the combined generated schema, and add rejection assertions for `mode: 'unknown'`, `mode: null`, and a response missing `mode`.
- Keep the existing runtime preview assertions in `FlightImportApiTest.previewBindsExactFileAndImportUpdatesMatchingFlightAtomically` and `FlightImportApiTest.scopedReplacementPreservesMatchedHistoryAndRemovedTargetsAcrossNumericIdReuseAndBackupRoundtrip`. Extend `FlightImportApiTest.flightMergeImportRequiresAuthenticationRoleFormatModeAndPreviewToken` to assert that a preview and an import request with an unsupported `mode` value such as `invalid` return `400` and leave the `snapshot(admin)` state unchanged.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- Backend API annotation changes: from `backend/`, run `./gradlew generateOpenApi` and review the ignored `contracts/openapi.yaml`; run this before the frontend tests because `frontend/src/api/schema.test.ts` reads that generated file. From `frontend/`, run `npm run api:types`, review the tracked `frontend/src/api/schema.d.ts` diff, and repeat `npm run api:types` to confirm it produces no further diff. Do not commit `contracts/openapi.yaml`.
- Review the regenerated `contracts/openapi.yaml` and `frontend/src/api/schema.d.ts` diffs against the pre-change baseline and confirm that only `FlightImportPreviewResponse.mode` changed; all other operations, schemas, descriptions, requiredness, and nullability stay identical.

## One-time manual verification

None.

## Acceptance criteria

- The regenerated OpenAPI contract declares `FlightImportPreviewResponse.mode` as a required string with the exact `enum` value set `merge` and `replace`, without `null`, `default`, or `format`.
- The tracked `frontend/src/api/schema.d.ts` declares `mode: "merge" | "replace"`, the combined schema accepts merge and replace preview responses and rejects `unknown`, `null`, and omitted `mode`, and a repeat `npm run api:types` produces no further diff.
- Regenerating `contracts/openapi.yaml` and `frontend/src/api/schema.d.ts` from the same backend sources changes only `FlightImportPreviewResponse.mode` compared with the pre-change baseline; all other operations, schemas, descriptions, requiredness, and nullability stay identical.
- Merge and replace previews still return their previous `mode`, `scope`, preview token, and flight counts, and preview and import requests with an unsupported mode still return `400` without writes.
- `./gradlew test`, `./gradlew checkstyleMain`, `./gradlew generateOpenApi`, `npm run api:types`, `npm run typecheck`, `npm test`, and `npm run build` pass.

## Optional: Specification changes

None.
