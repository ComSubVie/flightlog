# Dev-T21. Correct PILOT and VIEWER airfield permission guidance and captures

Draft from Compliance-07-20261202-0338: needs Ticket Author refinement before implementation

## Intent

The generated PILOT and VIEWER user guides tell readers that only ADMIN can create or edit airfields and that PILOT and VIEWER have the same read-only Airfields controls. The approved specifications, the frontend code, and the executed PILOT browser journey all show that a PILOT can create an airfield for a currently managed owner profile, edit it while managing that profile, and use the creator-coordinate picker. Because of the wrong equivalence, the PILOT guide reuses the VIEWER read-only register capture, which hides the PILOT create control. PILOT readers are told a permitted task is impossible, and VIEWER readers get a wrong description of other roles.

Source: Compliance-07-20261202-0338, report `## Findings` entry 1, at revision `04875f6fd858c6dfa584488426089865958a9ff5`: `docs/user-guide-content/pilot.md:87` says "Only ADMIN can create or edit an airfield or use the coordinate picker." and "PILOT and VIEWER have the same read-only Airfields controls, so both guides share this verified view captured in the less-privileged VIEWER session."; `docs/user-guide-content/pilot.md:89` references `{{capture:viewer-airfields-register-desktop|...}}`; `docs/user-guide-content/viewer.md:23` says "Only ADMIN can create or edit airfields or use the coordinate picker."; `docs/user-guide-content/pilot.md:5` says "You can browse all flight-log data"; `frontend/SPEC.md:35` says a PILOT sees "private airfield details only when they currently manage its owner profile or an explicitly shared pilot profile"; `frontend/SPEC.md:37` says "A PILOT can create an airfield only by selecting a currently managed owner profile, defaults it to private, and can edit/change visibility only while they manage its owner profile. ... The creator-coordinate picker is available to eligible ADMIN and PILOT creators."; `docs/SPEC.md:64` says "A pilot-created airfield must select a currently managed owner profile; current managers of that profile can edit it and change visibility"; `README.md:32` says "A PILOT can create one only for a currently managed owner profile ... Eligible ADMIN and PILOT creators may use the optional map-coordinate picker"; `frontend/src/features/resources/ResourceListView.vue:288` has `const canCreate = computed(() => auth.hasRole('ADMIN', 'PILOT'))`, which shows the `Add {{ resourceLabels[kind].singular }}` button at `:7-8`; `frontend/tools/browser-check.mjs:14361-14365` asserts the "PILOT shared-airfield create control" is visible in scenario "PILOT: browse all resource details" (`:14285`), which passed in this run; `frontend/tools/browser-check.mjs:1181-1188` maps `viewer-airfields-register-desktop` (scenario "shared read-only airfields register") to `guides: ["pilot", "viewer"]`, and `frontend/tools/user-guide.node-test.mjs:946-957` asserts that shared mapping; `harness/tickets/done/Dev-T3.md:12` says "Do not reuse a read-only image to illustrate a management action, omit a role-specific control or state needed by a task, or replace a role's verified journey with another role's journey."

## Scope and contract

- Correct the authored PILOT and VIEWER guide statements about airfield permissions and visibility so they match `docs/SPEC.md` and `frontend/SPEC.md`: PILOT creation only for a currently managed owner profile (default private), edit and visibility changes only while managing that owner profile, the creator-coordinate picker for eligible ADMIN and PILOT creators, and PILOT visibility of private airfields only through a managed owner or explicitly shared profile. Do not change product policy, permissions, or the specifications.
- Do not describe the PILOT and VIEWER Airfields views as equivalent. Give the PILOT guide its own capture from a verified PILOT journey checkpoint that shows the PILOT Airfields register with its create control, and stop sharing `viewer-airfields-register-desktop` with the PILOT guide. Whether the PILOT guide also documents the airfield create task with a form capture is for the Ticket Author to decide; if documented, it must come from a verified PILOT journey with synthetic data.
- Update the capture inventory, role-to-image mapping, and the node tests that currently assert the shared mapping. Keep the Dev-T3 deduplication rule for views that really are equivalent.
- Keep all existing privacy, synthetic-data, failure-handling, and cleanup behavior. Generated output stays ignored and is never staged or committed.
- `docs/user-guide-content/*.md` are also in the conversion set of open `Dev-T14` (Simple English rewrite, facts unchanged). Coordinate the order of the two tickets; this ticket changes facts, Dev-T14 does not.
- Out of scope: application behavior, permissions, API contracts, the specifications, `docs/user-guide/` hand edits, and `bugs-and-ideas.md`.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T21.md`
- `harness/tickets/done/Dev-T21.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `docs/user-guide-content/pilot.md`
- `docs/user-guide-content/viewer.md`
- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- A node test asserts that no capture shared between the PILOT and VIEWER guides comes from an airfield register scenario, and that the PILOT guide references a PILOT-role Airfields capture.
- A node test asserts the authored PILOT and VIEWER sources no longer contain "Only ADMIN can create or edit" airfield claims or the PILOT/VIEWER "same read-only Airfields controls" claim.
- The PILOT journey asserts the create control is visible at the new PILOT capture checkpoint before the screenshot is written.

Standard project checks (retain only those that apply):

- Frontend tooling changes: from `frontend/`, run `node --test tools/user-guide.node-test.mjs`, `npm run typecheck`, `npm test`, and `npm run build`.
- Guide generation: from the repository root, run `make user-guide` with no prestarted services and synthetic data only; do not stage or commit `docs/user-guide/`.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`.

## One-time manual verification

- Generate the guides with `make user-guide` and confirm by inspection that the PILOT Airfields image shows the PILOT session's create control and that the PILOT and VIEWER airfield text matches the specifications.

## Acceptance criteria (the Evaluator judges)

- The PILOT and VIEWER guides describe airfield creation, editing, visibility, and the coordinate picker consistently with `docs/SPEC.md:64-66` and `frontend/SPEC.md:35-37`.
- The PILOT guide's Airfields image comes from a verified PILOT checkpoint and shows the PILOT create control; the VIEWER guide keeps a read-only VIEWER capture.
- Applicable checks pass, and behavior outside the declared scope is unchanged.

## Optional: Specification changes

None.
