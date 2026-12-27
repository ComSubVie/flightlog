# Dev-T53. Restore the PILOT maintenance form guide capture identity and viewer comment prerequisite

Draft from Compliance-07-20261227-2211: needs Ticket Author refinement before implementation

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "frontend/tools/browser-check.mjs",
    "frontend/tools/user-guide.node-test.mjs"
  ],
  "checks": []
}
```

## Intent

`make user-guide` fails the PILOT `maintenance and comments` scenario at the `pilot-maintenance-form` capture because the capture region does not contain its expected task identity, the model name. The same failure stops the scenario before it posts the synthetic PILOT model comment, so the later `VIEWER: browse, back navigation, and read-only controls` scenario also fails its `pilot-authored synthetic model comment` assertion. Restore the capture identity evidence and keep the expected comment prerequisite created.

### Source

Source: Run `Compliance-07-20261227-2211`, report `## Findings` entry 2, at revision `610c2cb2d0b8af59cdb0ff866aad283246d25d66`: the documented command `FLIGHTLOG_BROWSER_EVIDENCE_DIR=... make user-guide` failed with `PILOT: maintenance and comments: FAIL — The pilot-maintenance-form capture region did not contain its expected synthetic task identity.` and `VIEWER: browse, back navigation, and read-only controls: FAIL — Expected pilot-authored synthetic model comment.`. `frontend/tools/browser-check.mjs:1223-1230` declares `pilot-maintenance-form` with `scope: "workspace"` and `target: ".maintenance-form"`; `frontend/tools/browser-check.mjs:30473` captures it with `setup.guideModelName` as the identity; `frontend/tools/browser-check.mjs:1651-1655` throws the quoted identity error; `frontend/tools/browser-check.mjs:11081-11099` builds the workspace text clip over the viewport; `frontend/tools/browser-check.mjs:11041-11057` scrolls the target into view; `frontend/src/features/resources/ResourceDetailView.vue:11-16` renders the model name in the detail heading, `frontend/src/features/resources/ResourceDetailView.vue:132-133` renders the pilot/model statistics section above it, and `frontend/src/features/resources/ResourceDetailView.vue:304` renders the maintenance form lower in the page; `frontend/tools/browser-check.mjs:31962-31966` asserts the comment that the failed scenario never creates.

## Scope and contract

- Make the `pilot-maintenance-form` capture include its expected model-name identity in the captured region, or capture the form with its verified identity and privacy coverage at the current model detail layout.
- Keep the identity assertion, the privacy guards, the capture name, the route, and the role mapping unchanged. Do not silence the assertion.
- Keep the PILOT maintenance and comment scenario creating the synthetic comment that the VIEWER scenario expects.
- Keep the capture inventory, `GUIDE_CAPTURE_MAP`, and the authored guide references consistent; update author alt text only when the captured content changes.
- Do not edit application code or tests outside the declared paths.
- Prerequisites: None.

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

- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`
- `docs/user-guide-content/pilot.md` (only if the authored capture alt text must change)

These paths are exact declarable paths in `harness/gates/commit-scope.java:55` and `harness/gates/commit-scope.java:65-67`.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- Add or extend a `frontend/tools/user-guide.node-test.mjs` case that fails when the maintenance form capture region omits the expected identity and passes when it contains it.
- Run `cd frontend && node --test tools/user-guide.node-test.mjs`; all tests must pass.
- Run `FLIGHTLOG_BROWSER_EVIDENCE_DIR=<fresh access-controlled directory> make user-guide` from the repository root; `PILOT: maintenance and comments` and `VIEWER: browse, back navigation, and read-only controls` must pass, and `pilot-maintenance-form.png`, `pilot-maintenance-note-form.png`, `pilot-maintenance-record-desktop.png`, and the viewer comment captures must be produced.
- Before committing Markdown, confirm `frontend/node_modules/.bin/prettier` is available, run `make -o install format-markdown FILES="<exact changed Markdown paths>"` from the repository root, review the changed files, and run `git diff --check` and `git diff --cached --check`.

## One-time manual verification

Inspect the regenerated `pilot-maintenance-form.png` and `pilot-maintenance-record-desktop.png`: the maintenance form and the saved maintenance entry, note, and synthetic comment must be visible and readable, and no credentials or non-synthetic identities may appear.

## Acceptance criteria

- `make user-guide` passes the `PILOT: maintenance and comments` and `VIEWER: browse, back navigation, and read-only controls` scenarios.
- The `pilot-maintenance-form` capture keeps its expected identity check and privacy coverage, and the captured image shows the described form.
- The PILOT scenario still creates the synthetic model comment before the VIEWER scenario reads it.
- Markdown formatting and whitespace checks pass, and the implementation diff changes only the declared paths.

## Optional: Specification changes

None.
