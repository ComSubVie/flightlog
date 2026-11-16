# Feature-T7. Allow pilot managers to edit their pilots' flights

## Intent

Allow a PILOT user to correct any flight whose actual recorded pilot they currently manage, including flights originally recorded by another manager or an administrator. This is the authorization prerequisite for permission-scoped flight-history imports that update or replace existing records. Currently the flight correction service and flight detail editor are administrator-only.

## Scope and contract

- Change the existing `PUT /api/flights/{id}` correction operation, not its URL or request/response shape. ADMIN remains permitted for every flight. A PILOT must manage the existing flight's actual pilot and the request's destination pilot; check both against current assignments before mutation. This permits reassignment between two managed pilots but prevents taking an unmanaged flight by changing its `pilotId` to a managed pilot or moving a managed flight to an unmanaged pilot. The original creator is irrelevant. Sharing or managing the flight's model alone does not grant flight correction permission.
- Use the existing service-layer role and typed pilot-manager authorization helpers. VIEWER and unauthenticated callers cannot correct flights. Manager revocation takes effect for subsequent requests; frontend visibility is not authorization.
- Preserve existing correction validation and semantics: the model must be associated with the requested actual pilot, supplied batteries must belong to that pilot and be active, the required battery array may be empty, takeoff time and positive duration remain required, and the optional event retains its current limit. Keep the same flight ID, update associations atomically, and never increment battery cycles for a correction.
- Record each successful correction and its `FLIGHT_CORRECTED` audit entry atomically with the actual authenticated actor. Remove the inaccurate administrator-only audit summary for corrections performed by a PILOT. Rejected corrections leave the full flight, battery cycles, and audit history unchanged.
- On `/flights/:id`, expose the existing `Edit details` action to an ADMIN or a PILOT managing that flight's actual pilot. Keep the existing takeoff time, duration, and incident/event editor; this ticket does not add a resource-reassignment UI. Its submission preserves the current pilot/model/airfield/battery IDs. Do not expose the editor based solely on management of another pilot associated with the shared model.
- Disable duplicate saves while a flight save is pending, but keep route navigation available. Capture the edited flight identity and ignore stale save, reload, error, and completion responses after navigation to a different record. A successful save retains the selected flight, refreshes its displayed details and audit history from authoritative state, closes the editor, and restores focus to `Edit details`. Returning to the flight register retains its prior filters/pagination and displays the updated data.
- Cancel closes the flight editor, discards its draft, preserves server data, sends no API request after prerequisite loads have completed, and restores focus to `Edit details`. Use actual browser keyboard input to establish focus behavior. A failed save surfaces the standard server error, preserves valid draft values while the same flight remains selected, and does not display success; a current authorization failure must not leave stale edit permissions presented as usable.
- Preserve `POST /api/flights`, both flight read routes, all role/manager assignment policies, and administrator-only maintenance corrections. Do not add flight deletion, import/export, new roles, new dependencies, or unrelated resource-editor changes in this prerequisite ticket.
- Update the three product/API/UI specifications consistently wherever they currently say flight corrections are administrator-only; keep the separate maintenance correction restriction. Update the PILOT user-guide source with the existing flight edit controls and new ownership boundary. Update flight operation annotations and regenerate/review the ignored OpenAPI contract; regenerate tracked frontend declarations if generation produces a type change.
- Sources inspected: `backend/src/main/java/com/flightlog/backend/flight/FlightController.java`, `FlightService.java`, `FlightRequest.java`, and `FlightResourceLookup.java` in the same package; `backend/src/main/java/com/flightlog/backend/security/AccessPolicy.java`; `backend/src/main/java/com/flightlog/backend/common/web/ApiExceptionHandler.java`; `frontend/src/features/resources/ResourceDetailView.vue`; the three specifications and PILOT user-guide source. References are path-only.
- Prerequisites: none. The subsequent import/export ticket depends on this ticket's accepted authorization behavior; this ticket does not depend on the open battery-guide feature.

### Public route and authorization inventory

| Route | Required policy | Named public regression |
| --- | --- | --- |
| `PUT /api/flights/{id}` | ADMIN: all flights. PILOT: manages both the existing and requested actual pilot, regardless of creator. VIEWER: denied. | `flight-correction-manager-matrix`, `flight-correction-reassignment-boundary`, `flight-correction-revocation` |
| `POST /api/flights` | Existing ADMIN or manager-of-requested-pilot policy unchanged. | `flight-correction-neighbor-preservation` |
| `GET /api/flights`, `GET /api/flights/{id}` | Existing authenticated read access and pagination/filters unchanged. | `flight-correction-neighbor-preservation` |
| `PUT /api/maintenance/{id}` | Existing ADMIN-only correction policy unchanged. | `flight-correction-neighbor-preservation` |

For the changed PUT route, preserve `200` for successful body-returning correction; `400` for binding/validation failures or model-pilot/wrong-pilot-battery mismatch; `401` for missing/invalid authentication; `403` for a denied role or existing/destination pilot management check; `404` for a missing flight or an ADMIN request referencing a missing pilot/model/airfield/battery; and `409` for a retired battery. These paths originate in the controller binding/validation, service authorization, resource lookup and battery validation, with `ApiExceptionHandler` and the existing security path producing their standard response shapes. Do not add speculative statuses or broaden another route's documented errors.

### Lesson provenance

None. Source: owner clarification on 2026-11-15 that pilots may edit any flight for an actual pilot they manage, including records created by another manager or administrator.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths, not Implementor edit/stage/commit permissions:

- `harness/plan.md`
- `harness/tickets/Feature-T7.md`
- `harness/tickets/done/Feature-T7.md`
- `harness/tickets/done/Dev-T5.md` — Orchestrator closeout only: repair only relative links to Feature-T7 that become stale when `harness/tickets/Feature-T7.md` moves to `harness/tickets/done/Feature-T7.md`. No Implementor edit/stage/commit permission; no changes to requirements, status, or prerequisite meaning beyond the link repair.
- `harness/tickets/Feature-T8.md` — Orchestrator closeout only: repair only the relative link to Feature-T7 that becomes stale when `harness/tickets/Feature-T7.md` moves to `harness/tickets/done/Feature-T7.md`. No Implementor edit/stage/commit permission; no changes to requirements, status, or prerequisite meaning beyond the link repair.

Additional implementation paths:

- `docs/SPEC.md`
- `backend/SPEC.md`
- `frontend/SPEC.md`
- `docs/user-guide-content/pilot.md`
- `frontend/tools/browser-check.mjs`

Backend/frontend source and tests are covered by the existing built-in prefixes. The OpenAPI output and generated user guides are ignored review artifacts, not implementation commits. Keep new reusable tests under the existing source/test trees and per-run evidence in the run folder.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests through public HTTP and the existing frontend/browser surface:

- `flight-correction-manager-matrix`: construct two PILOT users sharing management of one actual pilot, another unmanaged pilot, an ADMIN, and a VIEWER. Prove that each manager can correct flights originally recorded by the other manager and by the ADMIN, and that ADMIN can correct an unmanaged pilot's flight. Deny an authenticated non-manager PILOT, a VIEWER, and an unauthenticated caller. Include a shared model where the caller manages another associated pilot but not the flight's actual pilot; deny correction. Compare complete flight responses, associations, cycles, and complete paginated audit contents before/after every rejected request.
- `flight-correction-reassignment-boundary`: allow an ADMIN and a PILOT managing both source/destination actual pilots to reassign a flight using a destination-associated model and valid destination-owned batteries. Deny a PILOT who manages only the destination when attempting to take an unmanaged existing flight, and deny one who manages only the source when attempting to assign an unmanaged destination. Confirm the original flight ID is retained on success and every rejected request leaves the original state unchanged.
- `flight-correction-revocation`: allow correction while an assignment exists, revoke it through the ADMIN manager endpoint, and deny the same authenticated PILOT's next correction without flight/cycle/audit mutation. No fresh token or browser reload may be required to enforce the new assignment state.
- `flight-correction-validation-and-audit`: exercise empty, one, and multiple valid battery associations; invalid duration, missing required fields, over-limit event, model-pilot mismatch, wrong-pilot battery, missing flight/resources, and retired battery. Assert the existing applicable statuses and error field shapes. Successful ADMIN/PILOT corrections retain identity, store the full requested result, preserve cycles, and record the actual actor with `FLIGHT_CORRECTED`; failed corrections do not partially change associations or create audit entries.
- `flight-correction-neighbor-preservation`: retain existing ADMIN/managed/unmanaged flight creation coverage and successful authenticated non-admin flight list/get reads, including a later page and unchanged filter metadata. Prove that a managing PILOT remains forbidden from maintenance correction while ADMIN succeeds. Use `FlightLogApiIntegrationTest` and `ModelPilotSharingApiTest` as existing public-surface regression owners; add focused tests in existing files or a narrowly named backend API test under `backend/src/test/`, not a new test framework.
- `flight-editor-permission-and-refresh`: frontend tests and the real-browser PILOT journey show `Edit details` only for permitted flights, including an actual pilot whose profile arrives after the first pilot page. Verify the exact edited fields, retained resource IDs, refreshed detail/audit/register contents and preserved register filters/page after success. An unmanaged flight remains readable but not editable. Cover an HTTP authorization failure after manager revocation without optimistic success or draft loss.
- `flight-editor-pending-navigation`: keep navigation usable while a save or prerequisite read is deferred, navigate to a different flight, resolve the old request, and assert that the newly selected record, editor permissions, errors, and loading state are not overwritten. Return to the corrected flight and verify authoritative data and current edit eligibility.
- `flight-editor-keyboard-cancel`: in the existing real browser, wait for prerequisite reads, open `Edit details` with actual keyboard input, alter the draft, and activate Cancel with actual keyboard input. Observe no new API request starts across Cancel, unchanged complete flight data, closed editor, and focus on the invoking control. Cover successful save focus separately in `flight-editor-permission-and-refresh`.
- `flight-correction-contract`: regenerate the contract and assert the PUT operation describes both ADMIN and actual-pilot manager access, all applicable response statuses, and the unchanged `FlightRequest`/`FlightResponse` schema structure. Compare parsed schemas against an implementation-entry capture with the same generation inputs, ignoring mapping key order only; preserve array order and all values. Review all occurrences of flight/maintenance correction permissions across `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, and the changed PILOT guide source for contradictions. Exclude this ticket under both its open and done paths from searches for historical administrator-only wording.

Standard project checks:

- From `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- From `backend/`, run `./gradlew generateOpenApi` and review `contracts/openapi.yaml`; do not commit it. From `frontend/`, run `npm run api:types` and review/commit any resulting tracked declaration change.
- From `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- Run the configured real-Chrome journey through `make user-guide`, extending `frontend/tools/browser-check.mjs` with the focused correction scenarios. Do not assume optional preview scripts or add screenshot requirements.
- Format the implementation's four changed Markdown files with `make -o install format-markdown FILES="docs/SPEC.md backend/SPEC.md frontend/SPEC.md docs/user-guide-content/pilot.md"`, then run `git diff --check`. Generated guides and run evidence remain outside the implementation commit.

## One-time manual verification

Implementor-performed, using only synthetic isolated accounts/data established by the existing browser runner; no human-only approval is required:

1. In the ADMIN session, open `/pilots`, use `Add Pilot` to create a uniquely named synthetic profile, and open its detail. After the manager selector is loaded and enabled with exactly one option matching the synthetic PILOT username and role, assign that manager. Existing ADMIN `/api/users` and pilot reads must finish successfully; use `/register` first to create a synthetic PILOT if the supported fixture does not already contain one.
2. Create a READY model associated with that pilot through `/models`, and a synthetic airfield through `/airfields` if none is supplied by the fixture. Record an empty-battery flight through `/flights` as ADMIN, selecting the uniquely named pilot, model, and airfield only after their controls finish loading. Use the runner's existing isolated fixture and documented UI controls, not internal IDs injected into controls.
3. Sign in as the assigned PILOT, open the new flight from `/flights`, use `Edit details`, change duration/event, and `Save changes`. Confirm retained flight identity, refreshed values and audit actor, unchanged cycles, and returned keyboard focus. Repeat an edit with Cancel and confirm unchanged data and focus restoration.
4. Browse a flight for the fixture's unmanaged actual pilot: it remains readable, without an edit action. Return to the managed flight and open its editor as PILOT. In a separate ADMIN session, revoke the managed pilot assignment; submit the still-open PILOT editor. The save must fail explicitly and the editor must no longer present stale permissions as usable.
5. During a deferred synthetic save in the durable browser scenario, navigate to another flight and verify its details are not replaced by the old response.

If a required control or record cannot be reached, report the failing request and missing prerequisite. Do not use arbitrary delays, ambiguous name matches, direct component/internal mutation, or a different authorization identity to work around a failed acceptance step.

## Acceptance criteria (the Evaluator judges)

1. ADMIN and actual-pilot managers can correct the permitted existing flights, regardless of original creator, while both old and destination ownership checks prevent unauthorized reassignment. Revocation is effective on the next request. Verified by `flight-correction-manager-matrix`, `flight-correction-reassignment-boundary`, and `flight-correction-revocation`.
2. Correction preserves existing validation, identity, cycles, atomic associations, and accurate actor audit history, including no-side-effect failures with the documented statuses. Verified by `flight-correction-validation-and-audit`.
3. The flight editor exposes only permitted actions, preserves resource IDs, refreshes visible authoritative data, handles failed/pending/stale requests correctly, and restores keyboard focus after save/cancel without cancel requests. Verified by `flight-editor-permission-and-refresh`, `flight-editor-pending-navigation`, and `flight-editor-keyboard-cancel`.
4. Flight creation/read access and administrator-only maintenance correction remain unchanged. Baseline: implementation-entry revision, with identical callers, assignments, and request payloads; only flight correction access for a managing PILOT changes. Verified by `flight-correction-neighbor-preservation`.
5. Specifications, guide source and generated operation documentation consistently describe the new boundary without changing request/response structures; all applicable project checks pass. Verified by `flight-correction-contract` and the standard checks.

## Specification changes

`docs/SPEC.md`, `backend/SPEC.md`, and `frontend/SPEC.md` require the minimal consistent change from administrator-only flight correction to ADMIN or managers of both existing/destination actual pilots. Keep maintenance corrections administrator-only and all unrelated role/ownership invariants unchanged.
