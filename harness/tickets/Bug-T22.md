# Bug-T22. Constrain the flight-import preview mode to merge or replace

Draft from Compliance-02-20261220-1933: needs Ticket Author refinement before implementation

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/src/main/java/com/flightlog/backend/flight/FlightImportPreviewResponse.java",
    "frontend/src/api/schema.d.ts",
    "backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java",
    "frontend/src/api/schema.test.ts"
  ],
  "checks": []
}
```

## Intent

A flight-import preview returns only the validated request mode, `merge` or `replace`. The generated `FlightImportPreviewResponse.mode` property is an unconstrained string, so the tracked frontend declaration types it as `string` and the contract does not describe the closed mode values. The request query parameter already documents the `merge` and `replace` enum and the service rejects other values with `400`.

### Source

Source: Compliance-02-20261220-1933, report `## Findings` entry 2, at revision `8bd37eb9b870628dee6d1f245841545f07845fd1`: `backend/src/main/java/com/flightlog/backend/flight/FlightImportPreviewResponse.java:6` declares `public record FlightImportPreviewResponse(String previewToken, String mode,` without an enum annotation and `:10` defaults the short constructor to `"merge"`; `backend/src/main/java/com/flightlog/backend/flight/FlightImportService.java:37` calls `requireMode(request.mode())`, `:42` returns `request.mode()`, and `:126-128` reject any value other than merge or replace with `400`; `backend/SPEC.md:92` states "Support `merge` and explicit `replace`." and `backend/SPEC.md:94` states "Preview returns `mode`, explicit `scope`, and exact create/update/no-op/remove counts"; `backend/SPEC.md:145` requires annotations to describe the generated OpenAPI contract completely; tracked `frontend/src/api/schema.d.ts:1165` types `mode: string;`; `frontend/SPEC.md:7` requires API request and response types to come from the tracked generated declarations; the regenerated ignored `contracts/openapi.yaml` gives `FlightImportPreviewResponse.properties.mode` as `type: string` with no `enum`.

## Scope and contract

- In the generated contract, `FlightImportPreviewResponse.mode` remains a required non-null string with the explicit enum values `merge` and `replace`. Do not add a default or format.
- Change the tracked generated declaration so `FlightImportPreviewResponse['mode']` is `'merge' | 'replace'` and regenerate it with `npm run api:types` from `frontend/`; review the diff. Do not hand-edit `contracts/openapi.yaml`.
- Preserve the preview response behavior, including the merge default constructor, the nullable `scope`, the preview token, and the flight counts.
- Fix any frontend type errors caused by the narrower mode type without changing UI behavior. Do not change other operations or schemas.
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

- Extend the generated-OpenAPI assertions in `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java` to verify `FlightImportPreviewResponse.mode` is required, is a string enum with the exact values `merge` and `replace`, and has no other constraint changes.
- Extend `frontend/src/api/schema.test.ts` to assert the generated preview response type has `mode: 'merge' | 'replace'`, that a merge response and a replace response validate against the combined schema, and that an unknown mode value such as `unknown` fails validation.
- Retain the existing flight-import runtime tests for merge and replace previews and the `400` response for an unsupported mode.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- Backend API annotation changes: from `backend/`, run `./gradlew generateOpenApi` and review `contracts/openapi.yaml`; from `frontend/`, run `npm run api:types` and review the tracked diff.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.

## One-time manual verification

None.

## Acceptance criteria

- The regenerated OpenAPI contract declares `FlightImportPreviewResponse.mode` as a required string enum with exactly `merge` and `replace`.
- The tracked `frontend/src/api/schema.d.ts` declares `mode: "merge" | "replace"` and a repeat `npm run api:types` produces no further diff.
- Merge and replace previews still return their previous values and scopes, and an unsupported mode still returns `400` without writes.
- `./gradlew test`, `./gradlew checkstyleMain`, `./gradlew generateOpenApi`, `npm run api:types`, `npm run typecheck`, `npm test`, and `npm run build` pass, and no unrelated schema changes appear.

## Optional: Specification changes

None.
