# Dev-T53. Restore the PILOT maintenance form guide capture identity and viewer comment prerequisite

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "docs/user-guide-content/pilot.md",
    "frontend/tools/browser-check.mjs",
    "frontend/tools/user-guide.node-test.mjs"
  ],
  "checks": []
}
```

## Intent

`make user-guide` fails the PILOT `maintenance and comments` scenario at the `pilot-maintenance-form` capture because the capture region does not contain its expected task identity, the model name. The same failure stops the scenario before it posts the synthetic PILOT model comment, so the later `VIEWER: browse, back navigation, and read-only controls` scenario also fails its `pilot-authored synthetic model comment` assertion. Restore the capture identity evidence and keep the expected comment prerequisite created.

### Source

Source: Run `Compliance-07-20261227-2211`, report `## Findings` entry 2, at revision `610c2cb2d0b8af59cdb0ff866aad283246d25d66`: the documented command `FLIGHTLOG_BROWSER_EVIDENCE_DIR=... make user-guide` failed with `PILOT: maintenance and comments: FAIL — The pilot-maintenance-form capture region did not contain its expected synthetic task identity.` and `VIEWER: browse, back navigation, and read-only controls: FAIL — Expected pilot-authored synthetic model comment.`. `frontend/tools/browser-check.mjs:1223-1230` declares `pilot-maintenance-form` with `scope: "workspace"` and `target: ".maintenance-form"`; `frontend/tools/browser-check.mjs:30473` captures it with `setup.guideModelName` as the identity; `frontend/tools/browser-check.mjs:1648-1652` throws the quoted identity error; `frontend/tools/browser-check.mjs:11081-11102` builds the workspace text clip over the viewport; `frontend/tools/browser-check.mjs:11041-11057` scrolls the target into view; `frontend/src/features/resources/ResourceDetailView.vue:11-16` renders the model name in the detail heading, `frontend/src/features/resources/ResourceDetailView.vue:132-133` renders the pilot/model statistics section above it, and `frontend/src/features/resources/ResourceDetailView.vue:304` renders the maintenance form lower in the page; `frontend/tools/browser-check.mjs:31962-31966` asserts the comment that the failed scenario never creates.

## Scope and contract

- Change the `pilot-maintenance-form` capture to a discontiguous safe-scope capture that composes the model detail heading and the maintenance form. Set its `CAPTURE_INVENTORY` entry to `scope: "safe"`, `target: ".maintenance-form"`, `crop: [".detail-heading", ".maintenance-form"]`, and `documentRegionCapture: true`. The `.detail-heading` region contains the `h1` model name that `setup.guideModelName` identifies, and the `.maintenance-form` region contains the synthetic service date `2026-03-01` and the Record maintenance control.
- Keep the capture call `capture("pilot-maintenance-form", setup.guideModelName)` and the existing identity assertion and privacy guards. Do not silence, weaken, or bypass `assertSafeCaptureText`, forbidden credential checks, or forbidden identity checks. Keep zero padding and scale 1 for both crop entries so each written region stays inside its privacy-text scan; do not add padding without widening the privacy scan to cover the written pixels.
- Keep the `PILOT: maintenance and comments` scenario order: capture `pilot-maintenance-form` before the maintenance submission, create and save `setup.pilotComment` after that capture, and keep that comment creation before the `VIEWER: browse, back navigation, and read-only controls` scenario asserts `pilot-authored synthetic model comment`. Keep the `pilot-comment-form`, `pilot-maintenance-note-form`, and `pilot-maintenance-record-desktop` capture definitions and scenario steps unchanged.
- Keep the capture name, role `PILOT`, route `/models/:id`, scenario `maintenance creation form`, and `guides: ["pilot"]` unchanged. Keep `GUIDE_CAPTURE_MAP` and the single `pilot-maintenance-form` reference position in `docs/user-guide-content/pilot.md` unchanged.
- Replace the `pilot-maintenance-form` alt text `PILOT model workspace with the real maintenance form and synthetic service date before submission.` in `docs/user-guide-content/pilot.md` with `PILOT model detail heading with the model name and the real maintenance form with the synthetic service date before submission.` so the authored text describes the composed heading and form image.
- Do not edit application code, other capture definitions, or tests outside the declared paths. Dev-T52 is done and already changed the shared files. Open Dev-T54 and Dev-T55 also touch `frontend/tools/browser-check.mjs` and `frontend/tools/user-guide.node-test.mjs`. Implement this ticket without overlapping uncommitted edits with those tickets. While Dev-T54 or Dev-T55 remains open, `make user-guide` can still fail on their separately ticketed scenarios and leave `docs/user-guide/` unchanged; this ticket accepts only the two named scenarios and not a complete guide-set replacement.
- Prerequisites: None for the capture repair. The `make user-guide` integration check needs no prestarted services, local Chrome, and the local `.env` bootstrap administrator configuration documented in `README.md`.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T53.md`
- `harness/tickets/done/Dev-T53.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `docs/user-guide-content/pilot.md`
- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`

These paths are exact declarable paths in `harness/gates/commit-scope.java:55` and `harness/gates/commit-scope.java:65-67`.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- Update the `capture inventory is deterministic and role-specific Airfields views stay separate` test in `frontend/tools/user-guide.node-test.mjs`: add `{ name: "pilot-maintenance-form", crop: [".detail-heading", ".maintenance-form"] }` in inventory order between `pilot-battery-record-desktop` and `pilot-comment-form` in the exact `scope: "safe"` expectation. Leave every other expected entry, inventory name, role, route, scenario, and guide mapping unchanged.
- Update the `every retained and new guide capture keeps its independently specified role, route, task and guide mapping` test in `frontend/tools/user-guide.node-test.mjs`: add `pilot-maintenance-form` to the `privacyCrops` map with crop `[".detail-heading", ".maintenance-form"]`, keep the complete role, route, scenario, and guide mapping row unchanged, and keep the single-reference and useful-alt-text assertions passing.
- Extend the `ADMIN fixed-dialog and PILOT/VIEWER discontiguous-region captures keep deterministic field, highlight-clearance, and ordering guarantees` test in `frontend/tools/user-guide.node-test.mjs` to assert the exact `pilot-maintenance-form` metadata (`scope: "safe"`, `target: ".maintenance-form"`, `crop: [".detail-heading", ".maintenance-form"]`, `documentRegionCapture: true`, `role: "PILOT"`, `route: "/models/:id"`, `scenario: "maintenance creation form"`, `guides: ["pilot"]`). Assert the source order from `capture("pilot-maintenance-form", setup.guideModelName)` through `setup.pilotComment = "Synthetic PILOT guide comment"` to the VIEWER `assertBodyIncludes` check whose label is `pilot-authored synthetic model comment`, with the extracted source boundary extending through that VIEWER call. The metadata assertion must fail against the pre-fix `scope: "workspace"` definition. Keep the existing `pilot-comment-form`, `pilot-maintenance-note-form`, and `pilot-maintenance-record-desktop` capture assertions unchanged and passing.
- Keep the existing privacy and capture-text guard tests passing, including `guide privacy rejects exact configured identities and secrets without treating role names as accounts`, `capture text collection follows rendered adjacency and inspects visible live control text`, and the four `safe-scope capture preflight` tests.
- From `frontend/`, run `node --test tools/user-guide.node-test.mjs`; all tests must pass.

Standard project checks:

- Frontend change: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`; all must pass. `npm test` includes `tools/user-guide.node-test.mjs`. The tool-managed check runs these automatic frontend checks.
- Markdown change: confirm the repository-local `frontend/node_modules/.bin/prettier` is available. The tool-managed check formats and checks the changed `docs/user-guide-content/pilot.md` path automatically; require both formatting logs to exit 0. Run `git diff --check` and `git diff --cached --check`; both must pass.
- Guide-generation integration check: from the repository root, run `make user-guide` with no prestarted services and the local `.env` bootstrap administrator configuration. Confirm the output reports `PILOT: maintenance and comments: PASS` and `VIEWER: browse, back navigation, and read-only controls: PASS`, and reports no `pilot-maintenance-form` capture identity error. While Dev-T54 or Dev-T55 remains open, the command can still exit nonzero on their separately ticketed scenarios and leave `docs/user-guide/` unchanged; record those failures separately and do not attribute them to this ticket. `make user-guide` is not listed in `Execution profile.checks` while those related tickets remain open because it can still exit nonzero for their scenarios; the automatic frontend tests cover the durable regressions. After Dev-T54 and Dev-T55 are resolved, rerun `make user-guide` and confirm it exits 0, produces the complete guide set, and writes `docs/user-guide/pilot-maintenance-form.png`, `docs/user-guide/pilot-comment-form.png`, `docs/user-guide/pilot-maintenance-note-form.png`, and `docs/user-guide/pilot-maintenance-record-desktop.png`. Do not stage or commit `docs/user-guide/`.
- If retained browser diagnostics are needed, use `FLIGHTLOG_BROWSER_EVIDENCE_DIR=<fresh access-controlled absolute directory> make user-guide` as documented in `README.md`; that variable is optional and cannot replace the required `make user-guide` run.
- Confirm the implementation diff changes only the declared paths with `git diff --name-only`.

## One-time manual verification

After Dev-T54 and Dev-T55 are resolved and `make user-guide` exits 0, inspect `docs/user-guide/pilot-maintenance-form.png` and `docs/user-guide/pilot-maintenance-record-desktop.png`. The first image must show the readable model detail heading with the synthetic model name and the open maintenance form with the synthetic service date; the second must show the saved maintenance entry, note, and synthetic comment. Neither image may show credentials or a non-synthetic identity. While either ticket remains open, record this inspection as deferred; if this ticket closes first, name the remaining open guide-capture ticket in the handoff so it owns the deferred check, and do not claim the inspection is verified.

## Acceptance criteria

- The `pilot-maintenance-form` capture is a discontiguous safe-scope capture that composes `.detail-heading` and `.maintenance-form`, still passes its model-name identity assertion and privacy guards, and no longer fails the PILOT maintenance scenario.
- `make user-guide` reports `PILOT: maintenance and comments: PASS` and `VIEWER: browse, back navigation, and read-only controls: PASS` without the `pilot-maintenance-form` identity error. Failures limited to still-open Dev-T54 or Dev-T55 scenarios are recorded separately and not attributed to this ticket. Once both tickets resolve, `make user-guide` exits 0 and produces the complete guide set.
- The PILOT scenario still creates and saves the synthetic model comment before the VIEWER scenario reads it, and the existing comment, note, and saved-record capture definitions and steps remain unchanged.
- The updated `pilot-maintenance-form` alt text describes the composed heading and form image, the capture reference remains once in `docs/user-guide-content/pilot.md`, and `GUIDE_CAPTURE_MAP` and the other capture entries remain unchanged.
- The updated `frontend/tools/user-guide.node-test.mjs` inventory, privacy crop, metadata, and ordering assertions pass, including the metadata assertion that fails against the pre-fix `scope: "workspace"` definition; existing privacy and capture-text guard tests still pass.
- Frontend typecheck, tests, build, Markdown formatting, and whitespace checks pass, and the implementation diff changes only the declared paths.

## Optional: Specification changes

None.
