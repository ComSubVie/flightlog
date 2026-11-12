# Dev-T2. Generate role-specific user guides from verified browser journeys

## Intent

FlightLog has no user-guide generation workflow. Users and maintainers need concise, current instructions for the product's different roles, with screenshots that show real application states rather than manually maintained or illustrative captures.

## Scope and contract

- Prerequisite: Dev-T1 must be accepted. Reuse its real-browser scenarios and lifecycle helpers rather than duplicating browser or application process management.
- Add a documented repository-root `make user-guide` command that generates local, English-language guides for ADMIN, PILOT, and VIEWER from version-controlled guide content and verified browser journeys.
- Cover the role-appropriate tasks already present in the three authored guides, keeping steps, wording, role claims, and expected outcomes consistent with the current UI and `frontend/SPEC.md`. The required role/task-to-journey mapping is:

  | Role | Documented task or checkpoint | Required verified journey |
  | --- | --- | --- |
  | ADMIN | Manage account roles | At `/users`, verify the role selector offers ADMIN, PILOT, and VIEWER; temporarily change the synthetic VIEWER account to PILOT and verify the updated row, then restore it to VIEWER while leaving the synthetic manager account as PILOT. |
  | ADMIN | Assign or remove a pilot manager | At `/users` → **Manager assignments**, remove the synthetic manager, verify the unassigned state, assign that same synthetic PILOT account again, and verify the refreshed assignment. |
  | ADMIN | Manage shared airfields | At `/airfields`, use **Add Airfield** to create a synthetic location; open its record, use **Edit details**, save changed details, and verify the saved name and coordinates. |
  | PILOT | Manage a pilot profile | Sign in as the synthetic PILOT manager; open the managed pilot profile, use **Edit details**, save a change, and verify the refreshed value. |
  | PILOT | Browse flight-log data | After the other PILOT task journeys have created their synthetic records, verify readable list and detail views for Pilots, Models, Airfields, Flights, and Batteries, including related histories where available. |
  | PILOT | Manage models | At `/models`, use **Add Model** to create a model for the managed pilot; open the new model, save an edit, change its status through the visible status control, and verify each saved state. |
  | PILOT | Record a flight | At `/flights`, use **Add Flight** to select the managed pilot, its model, an airfield, and an active battery; save and verify the flight in the register and the related pilot, model, airfield, and battery histories. Read that same battery's cycle count immediately before and after the saved flight and verify it is unchanged, with the flight as the only intervening action affecting that battery. |
  | PILOT | Add a battery, record a charge, and understand retired batteries | At `/batteries`, use **Add Battery** for the managed pilot; open it, use **Record charge**, enter charged capacity and a pre-charge voltage for every cell, and use **Save charge**. Read that same battery's cycle count immediately before and after one successful charge and verify an increment of exactly one. Retire only this synthetic battery; verify it remains listed, cannot be charged, and is absent from the flight editor's active-battery choices. |
  | PILOT | Record maintenance and comments | On the managed model record, use **Add entry** and **Record maintenance** and verify the saved entry. Add a comment in the model's **Comments** panel and verify it persists without edit/delete controls. Expand the maintenance entry's **Notes & audit**, add a note, and verify it appears there. |
  | VIEWER | Browse permitted records and return to registers | For each of Pilots, Models, Airfields, Flights, and Batteries, open a synthetic record, verify its details and the related histories, comments, and audit history available for that entity, then use the visible **Back to ...** control and verify the register returns. Verify the Users & access link/control is absent and direct `/users` navigation returns to the non-admin view. |
  | VIEWER | Remain read-only while using supported comments | Verify no create, edit, status, manager, maintenance, charge, retire, or correction controls are exposed on the visited lists/details. On a supported model record, add a comment and verify it persists after reload; verify no comment edit/delete control is available. |

- These journeys verify visible UI behavior and guide claims only; they do not replace backend authorization tests or change role permissions. Perform documented create/edit/comment actions through the real UI. The existing browser runner may prepare prerequisite synthetic records through its setup helper, but must not use API setup as a substitute for a documented UI action.
- For each selector used by these expanded journeys whose options load asynchronously, select only after the control is enabled and populated with exactly one option matching the expected human-readable identity and context (for example, the managed pilot, a model assigned to it, an airfield, an eligible manager, or an active battery assigned to that pilot). Do not set hidden/internal values or use arbitrary delays. If a matching option is missing or ambiguous, fail and diagnose the actual response and prerequisite records.
- Generate navigable Markdown with role prerequisites, task steps, expected outcomes, relevant screenshots, and useful alternative text. Capture every screenshot from the actual application at the claimed route and completed state. Use only synthetic local data.
- The generated screenshot inventory is exactly the following 21 PNG basenames; preserve the six existing names and add the remaining role/task captures:

  | Role | Screenshot basenames |
  | --- | --- |
  | ADMIN | `admin-users-access-desktop`, `admin-manager-assignments-desktop`, `admin-airfields-register-desktop`, `admin-airfield-record-desktop` |
  | PILOT | `pilot-profile-record-desktop`, `pilot-model-register-desktop`, `pilot-model-record-desktop`, `pilot-flights-register-desktop`, `pilot-batteries-register-desktop`, `pilot-battery-record-desktop`, `pilot-maintenance-record-desktop` |
  | VIEWER | `viewer-pilots-register-desktop`, `viewer-pilot-record-desktop`, `viewer-model-register-desktop`, `viewer-model-record-desktop`, `viewer-airfields-register-desktop`, `viewer-airfield-record-desktop`, `viewer-flights-register-desktop`, `viewer-flight-record-desktop`, `viewer-batteries-register-desktop`, `viewer-battery-record-desktop` |

- Generate all output under `docs/user-guide/` and ignore that exact subtree. Keep generator code, journey definitions, and authored guide content tracked separately; generated Markdown and images must never be hand-edited, staged, or committed.
- The command must manage its own isolated local setup and processes, require no prestarted application services, and preserve the last complete guide output if generation fails. Report missing prerequisites, unsupported invocation, failed journeys, and cleanup failures explicitly; do not substitute fake screenshots, suppress a failed UI request, or report partial success.
- Keep the prior privacy protections: do not print configured credentials; capture only the application workspace, not account chrome; use synthetic accounts and records; and verify generated text and captures contain no credentials or real user data.
- For the two ADMIN access screenshots, capture only the genuine synthetic member row or synthetic pilot-assignment row after its verified action; do not include the configured bootstrap account or any other non-synthetic account identity. For every capture, verify its actual captured UI region contains only expected synthetic records; if unrelated/private data would appear, narrow the crop to the relevant real UI region rather than editing or redacting the page.
- Do not change application behavior, backend/API contracts, role permissions, or introduce extra libraries. Use the current English UI; application localization is not part of this ticket. Do not edit `frontend/SPEC.md`.
- The baseline for application behavior, API contracts, role permissions, and ordinary frontend test behavior is the starting Dev-T2 tree. Vary only the guide content and generation/browser-check tooling needed for this ticket.
- Dependencies: Dev-T1 accepted browser-check tooling; no new dependencies.
- The previous gate rejected the required authored sources `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md` as undeclared. This refinement authorizes their exact paths and the exact generator/test paths below; the previous retained implementation and failed run are not acceptance evidence. The failed run had no Evaluator verdict; re-run all requirements rather than assuming any prior implementation change was accepted.

### Product-owner decisions

- 2026-11-12 (superseded): Product-owner decision: “Authorize a bounded runner extension and exact scope allowance (recommended)”. Disposition: Decisions given, continue. Its restriction to capture/integration hooks and prohibition on expanding journey behavior or adding path allowances are retained as history but superseded by the decision below. Reusing rather than duplicating browser/process lifecycle remains required.
- 2026-11-12: Product-owner decision: “Authorize the necessary guide paths and additional verified journeys (recommended)”. Disposition: Decisions given, continue. This supersedes the earlier prohibition on expanding journey behavior and authorizes the role/task journeys and additional captures specified above. It preserves all original Dev-T2 requirements, adds no dependencies, and forbids duplicating browser or process lifecycle.
- 2026-11-12: Product-owner decision: “Fix it in a separate blocking ticket, then resume Dev-T2 (recommended)”. Disposition: Decisions given, continue. The existing exclusion on application-behavior and application-source changes remains in force; this decision does not authorize an application-source change on Dev-T2. Dev-T2 is blocked on the battery cycle-count display defect being fixed in a separate blocking bug ticket, independently evaluated and passed, and merged back into Dev-T2 before Dev-T2 resumes its required browser checks.

### Lesson provenance

- None.

### Scope-gate allowances

- `harness/plan.md`
- `harness/tickets/Dev-T2.md`
- `harness/tickets/done/Dev-T2.md`
- `frontend/tools/browser-check.mjs`
- `docs/user-guide-content/admin.md`
- `docs/user-guide-content/pilot.md`
- `docs/user-guide-content/viewer.md`
- `frontend/tools/user-guide.mjs`
- `frontend/tools/user-guide.node-test.mjs`

`harness/gates/commit-scope.java` already permits its own exact path as a built-in file. `.gitignore`, `Makefile`, and `frontend/package.json` are also already built-in exact paths. Add only the five new exact paths for the three guide sources and two user-guide tool files to `DECLARABLE_PATHS`; `frontend/tools/browser-check.mjs` is already an exact declarable path. Do not add a directory prefix, wildcard, generalized `docs/` or `docs/user-guide` allowance, or any unrelated path.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Extend Dev-T1's existing real-browser scenarios to cover every row in the role/task mapping above. Name and report the task scenarios distinctly, fail the run on wrong-role authentication, a missing or unexpected required control, an unsuccessful save, a failed dependent request, an unverified refreshed value, or an incomplete capture. Preserve existing Dev-T1 role-shell and read-only assertions.
- For every asynchronously populated selector used by these new browser journeys, add deterministic coverage for the not-yet-ready state and for zero or multiple options matching the expected identity/context. The selector may be used only when enabled and when exactly one matching option is present. On missing/ambiguous options, report the actual failed request or prerequisite state; never bypass the selector with an internal value or arbitrary delay. Keep this coverage limited to selectors used by the expanded journeys.
- `commit-scope.java` regression review also compares the `DECLARABLE_PATHS` change against its pre-implementation exact set and confirms that the only added entries are the five named guide-source/tool paths; no pre-existing declaration, prefix, pattern, or unrelated path is added, removed, or broadened.
- Required scenario assertions:
  - `ADMIN: account roles and manager assignments` verifies all role options, a temporary role change and restoration, manager removal, refreshed unassigned state, reassignment, and refreshed manager state.
  - `ADMIN: shared airfield create and edit` verifies the create form/save, the created record, edit/save, and the refreshed name and coordinates.
  - `PILOT: managed profile edit` verifies a saved profile change and refreshed value for the synthetic pilot managed by the signed-in PILOT.
  - `PILOT: model create, edit, and status` verifies model creation for the managed pilot, refreshed saved details, and the selected status.
  - `PILOT: flight and related histories` verifies the saved flight in its register and each related pilot/model/airfield/battery history, with the selected battery's cycle count unchanged by flight recording.
  - `PILOT: battery charge and retirement` verifies battery creation, every cell-voltage input, saved charge history, exactly one cycle increment, retired-battery visibility, no charge control, and exclusion from active flight choices.
  - `PILOT: maintenance and comments` verifies the saved maintenance entry, model comment persistence and append-only controls, and a maintenance-entry note under **Notes & audit**.
  - `PILOT: browse all resource details` runs after the other PILOT journeys, verifies readable list and detail data on all five resource routes, and checks their available related histories.
  - `VIEWER: browse, back navigation, and read-only controls` visits each of the five list/detail routes, verifies the available related data and histories, verifies return to each register, absence of management controls, and the non-admin `/users` behavior.
  - `VIEWER: supported comment` verifies adding a comment on a supported model record, its persistence after reload, and the absence of edit/delete controls.
- Reuse Dev-T1's browser, assertion, synthetic setup, and lifecycle helpers in `frontend/tools/browser-check.mjs`. Extend its existing setup only with synthetic prerequisite records needed by these journeys. `frontend/tools/user-guide.mjs` must call the existing `runBrowserChecks` entry point; it must not start services or Chrome, check ports, or implement another browser/process lifecycle.
- A clean-environment test invokes `make user-guide` with no prestarted services and verifies successful completion for all three roles, the expected guides, exactly the 21 screenshot basenames above, and cleanup of every process the command starts. Run `npm run browser-check` separately to verify the shared expanded journeys without guide capture.
- Output validation verifies every generated Markdown link and image reference resolves, every screenshot reference has meaningful nonempty alternative text, each screenshot is in the exact inventory and comes from its matching verified role/route checkpoint, the capture region excludes account chrome and configured/non-synthetic account identities while showing only expected synthetic records, and generated text/captures contain no configured credentials or non-synthetic account data.
- Before each screenshot is written, assert through the existing browser DOM helper that the actual capture region contains the expected synthetic record/task identity and excludes configured bootstrap usernames, passwords, tokens, and non-synthetic account identities. Capture the unmodified real UI region; never redact or rewrite page content to pass the check.
- Failure tests verify unsupported invocation and missing prerequisites fail nonzero before guide content or captures are generated or output is replaced; a failed task journey or cleanup failure is reported explicitly and preserves the exact prior complete output tree (same paths and file bytes); staging files are removed; and cleanup affects only processes started by the command. Verify success and failure output does not contain configured usernames/passwords, JWTs, or other credentials. Do not replace failed journeys with API-only assertions or fake captures.
- Verify `docs/user-guide/` remains ignored as that exact subtree, generated files are absent from Git tracking, and generation does not modify tracked application or harness inputs beyond the declared implementation paths.
- Extend `java harness/gates/commit-scope.java --self-test` with named positive and negative regression probes:
  - For each of `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, `docs/user-guide-content/viewer.md`, `frontend/tools/user-guide.mjs`, and `frontend/tools/user-guide.node-test.mjs`, a changed path passes when that exact path is declared and fails when undeclared.
  - `docs/user-guide-content/other.md` declared alongside the admin source and `frontend/tools/user-guide-preview.mjs` declared alongside the generator both fail. Declarations `docs/user-guide-content/`, `docs/`, `docs/user-guide/`, `frontend/tools/`, `docs/user-guide-content/*.md`, and `frontend/tools/user-guide.*` fail as unsupported allowances; an unrelated guide/tool path remains rejected.
  - The gate's own `harness/gates/commit-scope.java` path continues to pass without a declaration as a built-in exact file. All pre-existing gate self-tests continue to pass.

Standard project checks:

- From `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- Run `npm run browser-check` from `frontend/` and `make user-guide` from the repository root in real Chrome. Both commands must start their own isolated application setup and must not require prestarted services.
- Run backend tests and Checkstyle only if backend source or backend test fixtures change; no backend or API contract change is in scope. Documentation and tooling changes do not otherwise require a full backend build.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available; format the exact Markdown paths with `make -o install format-markdown FILES="<paths>"` from the repository root and run `git diff --check`.

## One-time manual verification

- Implementor-performed: with local bootstrap credentials configured, run `npm run browser-check` from `frontend/` and `make user-guide` from the repository root, from a clean setup with no prestarted services and real Chrome. The runner's synthetic setup must create the synthetic accounts, managed pilot, model, airfield, and active battery before the routes that depend on them. The airfield creation task starts at the usable `/airfields` register; model and battery creation start at their usable registers after the managed pilot exists; flight creation starts only after an active battery, model, pilot, and airfield exist; charge and maintenance start only after their UI-created records exist; viewer journeys start after the preceding role journeys have created the records and histories they inspect. The viewer's five list/detail journeys need successful list/detail, related-history where applicable, comments, and audit requests. If any dependent UI request fails, report the exact failing request and visible UI failure state; do not bypass it or continue as if successful.
- Route dependencies and fixture prerequisites for those journeys:

  | UI route | Required successful data requests | Fixture state established before navigation |
  | --- | --- | --- |
  | ADMIN `/users` | `GET /api/users`, `GET /api/pilots`; UI actions use `PATCH /api/users/{id}/role`, `POST /api/pilots/{id}/managers`, and `DELETE /api/pilots/{id}/managers/{userId}`. | Bootstrap ADMIN, synthetic PILOT and VIEWER accounts, and a synthetic pilot already assigned to the PILOT account. |
  | ADMIN `/airfields` and its new detail route | `GET /api/airfields`, `GET /api/airfields/{id}`; UI create/edit use `POST /api/airfields` and `PUT /api/airfields/{id}`. | One pre-existing synthetic airfield for later flight setup; create the guide's additional airfield through the UI before opening its detail. |
  | PILOT `/pilots/:id` | `GET /api/pilots/{id}`, `GET /api/pilots`, `GET /api/models`, `GET /api/airfields`, `GET /api/batteries` for related records, related `GET /api/flights?pilotId=…`, and `GET /api/pilots/{id}/comments` plus `/audit`. | Existing synthetic managed pilot; pilot/model/airfield/battery lists return successfully. Empty related history is valid until a flight is recorded. |
  | PILOT `/models` and new `/models/:id` | Register: `GET /api/pilots`, `GET /api/models`. Detail: `GET /api/models/{id}`, the pilot/model/airfield lists, related `GET /api/flights?modelId=…`, `GET /api/models/{id}/maintenance`, comments, and audit. UI create/edit/status use `POST /api/models`, `PUT /api/models/{id}`, and `PATCH /api/models/{id}/status`. | Existing synthetic managed pilot before opening the register; create the guide's model through the UI before opening its detail. |
  | PILOT `/batteries` and new `/batteries/:id` | Register: `GET /api/pilots`, `GET /api/batteries`. Detail: `GET /api/batteries/{id}`, the pilot/model/airfield lists, related `GET /api/flights?batteryId=…`, `GET /api/batteries/{id}/charges`, comments, and audit. UI create/charge/retire use `POST /api/batteries`, `POST /api/batteries/{id}/charges`, and `POST /api/batteries/{id}/retire`. | Existing managed pilot and a separate active synthetic battery for flight recording; create the guide's battery through the UI before opening its detail. |
  | PILOT `/flights` | `GET /api/pilots`, `GET /api/models`, `GET /api/airfields`, `GET /api/batteries`, and `GET /api/flights`; UI creation uses `POST /api/flights`. | Managed pilot, its model, an airfield, and an active battery all exist before opening the create form. |
  | VIEWER lists and details for Pilots, Models, Airfields, Flights, and Batteries | Corresponding `GET /api/{resource}` and `GET /api/{resource}/{id}` requests; related `GET /api/flights` requests where available; `GET /api/{resource}/{id}/comments` and `/audit`; `GET /api/models/{id}/maintenance` or `GET /api/batteries/{id}/charges` where applicable. | All synthetic records, the saved flight, maintenance entry, charge, and comments have been created by the preceding journeys. No viewer route is opened before those prerequisites exist. |

  Establish the sequence through `createSyntheticSetup` and the preceding named UI journeys; it is not circular. If a required request fails, report its request and visible UI failure instead of suppressing it or substituting a direct API action for the documented task.

- Inspect each generated guide and its referenced captures against the mapping and `frontend/SPEC.md`. Confirm each capture shows the claimed completed state on the claimed route, all links and alternative text are useful, the output is local and ignored, no credentials or real user data appear, and a forced journey failure preserves the previous complete output.
- Human-only verification: review whether each role's task wording and screenshot framing are understandable to a user unfamiliar with the codebase; record this wording/framing judgment separately from automated test results.

## Acceptance criteria (the Evaluator judges)

- `make user-guide` produces complete, navigable English guides for ADMIN, PILOT, and VIEWER, and the real-browser scenarios verify every role/task/checkpoint in the scope mapping. The named role/task scenarios above are the durable evidence.
- The generated screenshot inventory is exactly the 21 named captures, each produced from a completed real-application state for the matching role and route. Links, images, and meaningful alternative text resolve and validate.
- The guides accurately describe current UI behavior and role permissions, use only synthetic data, expose no credentials or private data, and retain every original role/task requirement without adding user-facing policy.
- All guide output is under the exact ignored `docs/user-guide/` subtree and is never committed; authored sources remain tracked; the gate admits only the exact authorized paths; generation leaves unrelated tracked files unchanged from the clean pre-run checkout. The named generator-isolation and gate regression checks plus the `DECLARABLE_PATHS` diff audit verify these boundaries.
- Missing prerequisites, unsupported invocation, failed journeys, and cleanup failures produce explicit non-success outcomes before guide output is replaced; a failed run preserves the previous complete output and cleans up only resources it started. The named failure tests verify these outcomes.
- Dev-T1 browser-check lifecycle helpers remain the sole browser/process lifecycle implementation; no dependency, application behavior, authorization, API contract, or standard frontend behavior changes. The frontend and browser checks above verify the declared tooling scope.
- Human-only wording and screenshot-framing review is recorded separately from automated test results.

## Optional: Specification changes

None.
