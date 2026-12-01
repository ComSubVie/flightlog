# Dev-T19. Decide and document the airfield-list pilotId filter

Draft from Compliance-02-20261201-2321: needs Ticket Author refinement before implementation

## Intent

`GET /api/airfields` accepts an optional `pilotId` query parameter. The generated contract exposes it without a description, and no approved specification documents it. The frontend uses it to choose airfields for a selected flight pilot. The parameter is only effective for some roles and pilot IDs, and other cases fall back silently. Because the approved documents do not say what it should do, an owner decision is needed before the contract and specification can describe it.

Source: Compliance-02-20261201-2321, report `## Findings` entry 5, at revision `5c7b25888fb5421015b7264db8528d9f5dc79a61`: generated `contracts/openapi.yaml:2072-2077` lists `- name: pilotId`, `in: query`, `required: false`, `type: integer`, `format: int64` with no description; `backend/src/main/java/com/flightlog/backend/airfield/AirfieldController.java:46` binds `@RequestParam(required = false) Long pilotId`; `backend/src/main/java/com/flightlog/backend/airfield/AirfieldService.java:55-68` ignores it for ADMIN (all airfields) and non-PILOT roles (public only). For a PILOT who can manage `pilotId`, it returns public airfields plus that profile's visible airfields; otherwise it returns public airfields plus those visible to every profile the PILOT manages. `backend/SPEC.md:39` documents airfield listing only as "All authenticated roles may list/read public airfields, while ADMIN and current owner-profile or shared-profile managers may also read private fields" and names no `pilotId` filter, whereas `backend/SPEC.md:35` documents the models filter ("`GET /api/models` accepts an optional `pilotId` filter"); `frontend/src/services/flightlogApi.ts:105-107` sends `&pilotId=` and `frontend/src/features/resources/ResourceEditor.vue:574` calls `flightlogApi.airfields.list(page, 20, pilotId)`; `frontend/SPEC.md:63` requires flight "model and airfield selection" to be "dependent on the selected actual pilot" and to "exclude ineligible records"; `harness/checks/Compliance-02.md:20` requires "every operation in the contract is documented".

## Scope and contract

- Decision needed before implementation. Competing positions: the generated contract and implementation expose an optional `pilotId` filter on `GET /api/airfields` with the role-dependent behavior quoted in the `Source:` line, and the frontend relies on it. `backend/SPEC.md:39` documents an unfiltered visibility-based list and is silent about the parameter. The owner must decide whether `pilotId` is a supported filter and, if so, its semantics for each role and case: ADMIN, VIEWER, a PILOT who manages the given pilot, a PILOT who does not, and an unknown ID. The alternative is to leave it unsupported, which would require a separate frontend/API change. This draft does not prescribe an answer.
- After the decision, `backend/SPEC.md` and the operation's parameter annotation (description, and the generated contract) describe the agreed behavior completely. Any behavior change needed to match the decision is stated explicitly by the Ticket Author.
- Regenerate and review `contracts/openapi.yaml` (ignored) and `frontend/src/api/schema.d.ts` (tracked) after annotation changes.
- Out of scope: other airfield operations, `docs/user-guide/`, and `bugs-and-ideas.md`.
- Prerequisites: owner decision above.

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

- A backend OpenAPI test asserts the `pilotId` parameter's name, `in: query`, explicit `required: false`, format `int64`, and a non-empty description.
- Public HTTP tests cover each decided case with an identified caller: ADMIN, VIEWER, a PILOT with a managed `pilotId`, a PILOT with an unmanaged or unknown `pilotId`, and omission. Each asserts the decided result set. Reuse existing tests where they already assert it.

Standard project checks (retain only those that apply):

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- Backend API annotation changes: from `backend/`, run `./gradlew generateOpenApi` and review `contracts/openapi.yaml`; from `frontend/`, run `npm run api:types` and review the diff.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`.

## One-time manual verification

- None.

## Acceptance criteria (the Evaluator judges)

- The recorded owner decision is implemented. `backend/SPEC.md` and the generated contract describe the `GET /api/airfields` `pilotId` parameter consistently, or the parameter is removed together with its frontend use if the decision says so.
- Behavior outside the decision is unchanged, and applicable project checks pass.

## Optional: Specification changes

`backend/SPEC.md` (airfield listing) may change to record the decided `pilotId` semantics. If the frontend use changes, `frontend/SPEC.md` may change as well. Review both for consistency with `docs/SPEC.md` airfield visibility rules.
