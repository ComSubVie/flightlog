# Dev-T21. Correct PILOT and VIEWER airfield permission guidance and captures

Draft from Compliance-07-20261202-0338: refined for implementation

## Intent

The generated PILOT and VIEWER user guides incorrectly say that only ADMIN can create or edit airfields and that both roles have the same read-only Airfields controls. The approved specifications and frontend show that a PILOT can create an airfield for a currently managed owner profile, edit it while managing that profile, and use the creator-coordinate picker when eligible. A PILOT can read private airfields only through a currently managed owner profile or an explicitly shared profile. The PILOT guide also overstates access by saying that PILOTs can browse all flight-log data. The PILOT guide reuses the VIEWER read-only register capture, hiding the PILOT create control.

Source: Compliance-07-20261202-0338, report `## Findings` entry 1, at revision `04875f6fd858c6dfa584488426089865958a9ff5`: `docs/user-guide-content/pilot.md:87` says "Only ADMIN can create or edit an airfield or use the coordinate picker." and "PILOT and VIEWER have the same read-only Airfields controls, so both guides share this verified view captured in the less-privileged VIEWER session."; `docs/user-guide-content/pilot.md:89` references `{{capture:viewer-airfields-register-desktop|...}}`; `docs/user-guide-content/viewer.md:23` says "Only ADMIN can create or edit airfields or use the coordinate picker."; `docs/user-guide-content/pilot.md:5` says "You can browse all flight-log data"; `frontend/SPEC.md:35` says a PILOT sees "private airfield details only when they currently manage its owner profile or an explicitly shared pilot profile"; `frontend/SPEC.md:37` says "A PILOT can create an airfield only by selecting a currently managed owner profile, defaults it to private, and can edit/change visibility only while they manage its owner profile. ... The creator-coordinate picker is available to eligible ADMIN and PILOT creators."; `docs/SPEC.md:64` says "A pilot-created airfield must select a currently managed owner profile; current managers of that profile can edit it and change visibility"; `README.md:32` says "A PILOT can create one only for a currently managed owner profile ... Eligible ADMIN and PILOT creators may use the optional map-coordinate picker"; `frontend/src/features/resources/ResourceListView.vue:288` has `const canCreate = computed(() => auth.hasRole('ADMIN', 'PILOT'))`, which shows the `Add {{ resourceLabels[kind].singular }}` button at `:7-8`; `frontend/tools/browser-check.mjs:14361-14365` asserts the "PILOT shared-airfield create control" is visible in scenario "PILOT: browse all resource details" (`:14285`), which passed in this run; `frontend/tools/browser-check.mjs:1181-1188` maps `viewer-airfields-register-desktop` (scenario "shared read-only airfields register") to `guides: ["pilot", "viewer"]`, and `frontend/tools/user-guide.node-test.mjs:946-957` asserts that shared mapping; `harness/tickets/done/Dev-T3.md:12` says "Do not reuse a read-only image to illustrate a management action, omit a role-specific control or state needed by a task, or replace a role's verified journey with another role's journey."

## Scope and contract

- Correct the authored PILOT and VIEWER guide statements to match `docs/SPEC.md` and `frontend/SPEC.md`: PILOTs can read all flights, but can read private airfields only through a currently managed owner profile or an explicitly shared profile; they can create an airfield only for a currently managed owner profile, with `PRIVATE` as the default; they can edit the airfield and change its visibility only while they manage its owner profile; and eligible ADMIN and PILOT creators can use the coordinate picker. VIEWERs can read public airfields but cannot create or edit them or use the creator-coordinate picker. Do not change product policy, permissions, or specifications.
- Replace the PILOT guide's "browse all flight-log data" claim with wording that matches the approved role permissions. Do not imply that PILOTs can read every private airfield or every resource.
- Do not describe PILOT and VIEWER Airfields views as equivalent. Add a dedicated capture named `pilot-airfields-register-desktop` from the verified PILOT journey checkpoint at `/airfields`. It must show the PILOT session's visible, enabled `Add Airfield` control. Keep `viewer-airfields-register-desktop` as the read-only VIEWER capture and remove the PILOT guide from its role mapping.
- Do not add a PILOT airfield-create form walkthrough or form capture. The guide needs a distinct register view to show the permitted create control; this ticket does not add create-task instructions.
- Update the capture inventory, role-to-image mapping, and the node tests that currently assert the shared mapping. Keep the Dev-T3 deduplication rule for views that really are equivalent.
- Keep all existing privacy, synthetic-data, failure-handling, and cleanup behavior. Generated output stays ignored and is never staged or committed.
- `docs/user-guide-content/pilot.md` and `docs/user-guide-content/viewer.md` are also in Dev-T14's fixed conversion set. Coordinate both tasks so the factual corrections and any Simple English rewrite are preserved regardless of execution order; Dev-T14 must retain the corrected permissions, capture roles, and meaning.
- Out of scope: application behavior, permissions, API contracts, the specifications, `docs/user-guide/` hand edits, and `bugs-and-ideas.md`.
- Prerequisites: None; coordinate with Dev-T14 as stated above.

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

- `user-guide.node-test.mjs` asserts that `pilot-airfields-register-desktop` is a PILOT-role capture referenced only by the PILOT guide, while `viewer-airfields-register-desktop` remains a VIEWER-role capture referenced only by the VIEWER guide. No airfield-register capture is shared between those guides.
- `user-guide.node-test.mjs` asserts that the PILOT and VIEWER source text contains no claim that only ADMIN can create or edit airfields, no claim that their Airfields controls are the same, and no claim that PILOTs can browse all flight-log data. It also checks the stated PILOT create, edit, visibility, default-private, and eligible-coordinate-picker permissions and the VIEWER read-only public-airfield permissions against the agreed wording.
- The PILOT browser journey waits for the `/airfields` register to finish loading, then asserts exactly one visible, enabled control named `Add Airfield` before writing `pilot-airfields-register-desktop`. The visibility regression includes a control with layout geometry hidden by CSS on itself and on an ancestor; neither may satisfy the assertion.
- The VIEWER browser journey asserts that no visible, enabled `Add Airfield` control is present before writing `viewer-airfields-register-desktop`.
- Existing privacy, synthetic-data, and cleanup tests continue to pass for both role-specific Airfields captures.

Standard project checks (retain only those that apply):

- Frontend tooling changes: from `frontend/`, run `node --test tools/user-guide.node-test.mjs`, `npm run typecheck`, `npm test`, and `npm run build`.
- Guide generation: from the repository root, run `make user-guide` with no prestarted services and synthetic data only; do not stage or commit `docs/user-guide/`.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`.

## One-time manual verification

- Generate the guides with `make user-guide` and confirm by inspection that the PILOT Airfields image shows the PILOT session's create control and that the PILOT and VIEWER airfield text matches the specifications.
- Review the PILOT permissions against `docs/SPEC.md` and `frontend/SPEC.md`; confirm the image comes from a PILOT session and the VIEWER image remains read-only.

## Acceptance criteria (the Evaluator judges)

- The PILOT and VIEWER guides describe airfield creation, editing, visibility, and coordinate-picker access consistently with `docs/SPEC.md` and `frontend/SPEC.md`; the PILOT guide does not claim access to all flight-log data.
- The PILOT guide's Airfields image comes from a verified PILOT checkpoint and shows its visible, enabled create control; the VIEWER guide keeps a separate read-only VIEWER capture.
- Applicable checks pass, and behavior outside the declared scope is unchanged.

## Optional: Specification changes

None.
