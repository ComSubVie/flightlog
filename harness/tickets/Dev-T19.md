# Dev-T19. Decide and document the airfield-list pilotId filter

Draft from Compliance-02-20261201-2321: owner decision recorded; refined for implementation

## Intent

`GET /api/airfields` accepts an optional `pilotId` query parameter. The generated contract exposes it without a description, and no approved specification documents its role-dependent behavior. The frontend sends the selected pilot ID when loading airfields for a flight. The owner has decided to document the current behavior and keep the API unchanged.

Source: Compliance-02-20261201-2321, report `## Findings` entry 5, at revision `5c7b25888fb5421015b7264db8528d9f5dc79a61`: generated `contracts/openapi.yaml:2072-2077` lists `- name: pilotId`, `in: query`, `required: false`, `type: integer`, `format: int64` with no description; `backend/src/main/java/com/flightlog/backend/airfield/AirfieldController.java:46` binds `@RequestParam(required = false) Long pilotId`; `backend/src/main/java/com/flightlog/backend/airfield/AirfieldService.java:55-68` ignores it for ADMIN (all airfields) and non-PILOT roles (public only). For a PILOT who can manage `pilotId`, it returns public airfields plus that profile's visible airfields; otherwise it returns public airfields plus those visible to every profile the PILOT manages. `backend/SPEC.md:39` documents airfield listing only as "All authenticated roles may list/read public airfields, while ADMIN and current owner-profile or shared-profile managers may also read private fields" and names no `pilotId` filter, whereas `backend/SPEC.md:35` documents the models filter ("`GET /api/models` accepts an optional `pilotId` filter"); `frontend/src/services/flightlogApi.ts:105-107` sends `&pilotId=` and `frontend/src/features/resources/ResourceEditor.vue:574` calls `flightlogApi.airfields.list(page, 20, pilotId)`; `frontend/SPEC.md:63` requires flight "model and airfield selection" to be "dependent on the selected actual pilot" and to "exclude ineligible records"; `harness/checks/Compliance-02.md:20` requires "every operation in the contract is documented".

## Scope and contract

- Owner decision: document the current behavior and do not change runtime behavior. The behavior is safe because each role still receives only airfields within its existing visibility scope; for PILOTs, an omitted, unknown, or unmanaged `pilotId` falls back to the caller's full currently managed-profile visibility. State this fallback explicitly rather than describing `pilotId` as a strict filter in every case.
- Document the complete behavior in `backend/SPEC.md` and the `GET /api/airfields` parameter description: ADMIN receives all airfields and the parameter has no effect; VIEWER receives public airfields and the parameter has no effect; PILOT receives public airfields plus airfields visible through a specified profile when the PILOT currently manages that profile. If the PILOT omits `pilotId`, supplies an unknown ID, or supplies an unmanaged profile ID, return public airfields plus those visible through all profiles the PILOT currently manages; if the PILOT manages no profiles, return public airfields only. Visibility through a profile includes its owner-visible and explicitly shared airfields. The parameter does not grant access.
- Preserve the existing optional query shape and all runtime behavior. Do not change the frontend request, API authorization, filtering, or fallback behavior. The valid selected-pilot request used by the flight form remains consistent with `frontend/SPEC.md`; review the relevant wording and do not change it unless a contradiction is found.
- Regenerate and review `contracts/openapi.yaml` (ignored) after the annotation change. Run `npm run api:types` and review `frontend/src/api/schema.d.ts` (tracked); include it only if generation produces a required change.
- Out of scope: other airfield operations, `docs/user-guide/`, and `bugs-and-ideas.md`.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T19.md`
- `harness/tickets/done/Dev-T19.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- None. `backend/SPEC.md`, `frontend/SPEC.md`, `backend/src/`, and `frontend/src/` are within the built-in commit-scope allowlist.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- A focused backend OpenAPI regression named `airfieldPilotIdParameterDocumentsRoleBehavior` asserts the `GET /api/airfields` `pilotId` parameter's name, `in: query`, explicit `required: false`, format `int64`, and a description that states the role-dependent behavior and fallback.
- Public HTTP tests in `AirfieldPrivacyApiTest` assert complete result sets with `size=100`: ADMIN receives all airfields with omitted, managed, unmanaged, and unknown numeric IDs; VIEWER receives only public airfields with each of those inputs; a PILOT with two managed profiles receives public plus the selected profile's owner-visible and explicitly shared airfields for a managed ID, and public plus both managed profiles' visible airfields for omitted, unmanaged, and unknown IDs; a PILOT with no managed profiles receives only public airfields for omitted, unmanaged, and unknown IDs. Include private fields outside the caller's managed/shared scope as negative controls. Each request uses the named caller role/identity and expects the current `200` response.

Standard project checks (retain only those that apply):

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Backend API annotation changes: from `backend/`, run `./gradlew generateOpenApi` and review the ignored `contracts/openapi.yaml`; do not edit or commit that generated file. From `frontend/`, run `npm run api:types` and review the tracked declaration diff. If type generation changes tracked frontend declarations, also run `npm run typecheck`, `npm test`, and `npm run build`; if it produces no frontend diff, no frontend application checks are required.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`.

## One-time manual verification

- Compare `backend/SPEC.md`, the `GET /api/airfields` OpenAPI parameter description, and `frontend/SPEC.md`. Confirm the role-dependent fallback is explicit, does not claim that every supplied ID strictly filters, and does not imply that the parameter grants access.

## Acceptance criteria (the Evaluator judges)

- `backend/SPEC.md` and the generated contract describe the optional `GET /api/airfields` `pilotId` parameter and all current role-dependent results and fallbacks consistently.
- Public HTTP regressions prove the documented results for ADMIN, VIEWER, PILOTs with two managed profiles, and a PILOT with no managed profiles; private airfields outside the caller's visibility remain excluded.
- Runtime behavior and frontend behavior remain unchanged; applicable backend, OpenAPI, type-generation, and Markdown checks pass.

## Optional: Specification changes

`backend/SPEC.md` (airfield listing) changes to record the current `pilotId` semantics. Do not change `frontend/SPEC.md` or `docs/SPEC.md`; review them for consistency with the documented behavior and report a contradiction rather than changing product policy.
