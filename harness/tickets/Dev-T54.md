# Dev-T54. Fit the PILOT battery record guide capture within the viewport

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

`make user-guide` fails the PILOT `retire a charged guide battery` scenario when it captures `pilot-battery-record-desktop`. The safe-scope capture region is the union of the four crop elements from the detail heading through the charge list. That union is taller than the visible viewport at the current battery detail layout, so `captureGeometry` rejects the clip. Frame the PILOT battery record capture so the described content stays visible and readable within the capture contract.

### Source

Source: Run `Compliance-07-20261227-2211`, report `## Findings` entry 3, at revision `610c2cb2d0b8af59cdb0ff866aad283246d25d66`: the documented command `FLIGHTLOG_BROWSER_EVIDENCE_DIR=... make user-guide` failed with `PILOT: retire a charged guide battery: FAIL — The guide screenshot area was unavailable or outside the visible application workspace.`. `frontend/tools/browser-check.mjs:1213-1221` declares `pilot-battery-record-desktop` with `scope: "safe"`, `target: ".charge-list"`, and `crop: [".detail-heading", ".detail-grid", ".battery-detail-health", ".charge-list"]`; `frontend/tools/browser-check.mjs:30835` captures it; `frontend/tools/browser-check.mjs:1439-1445` derives the safe clip from `workspace`, and `frontend/tools/browser-check.mjs:1454-1464` throws the quoted error when the clip does not fit the viewport; `frontend/tools/browser-check.mjs:11090-11096` derives the safe text region from the crop union; `frontend/src/features/resources/ResourceDetailView.vue:134-145` renders the battery health charts section between the detail grid and the charge list.

## Scope and contract

- Change the `pilot-battery-record-desktop` capture framing so its described content (battery details, health summary and charts, saved charge history, and retired state) is captured within the viewport contract, for example by splitting the region or narrowing it to the task content.
- Keep the capture name, role, route, privacy scope rules, identity assertion, and the guide reference mapping unchanged unless the authored reference must follow a changed image set.
- Keep the privacy coverage of the written region intact; do not widen the safe-scope crop to cover content the task does not describe.
- Keep the capture inventory, `GUIDE_CAPTURE_MAP`, and the authored guide references consistent.
- Do not edit application code or tests outside the declared paths.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T54.md`
- `harness/tickets/done/Dev-T54.md`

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

- Add or extend a `frontend/tools/user-guide.node-test.mjs` case covering the new `pilot-battery-record-desktop` region and its privacy coverage.
- Run `cd frontend && node --test tools/user-guide.node-test.mjs`; all tests must pass.
- Run `FLIGHTLOG_BROWSER_EVIDENCE_DIR=<fresh access-controlled directory> make user-guide` from the repository root; `PILOT: retire a charged guide battery` must pass and `pilot-battery-record-desktop.png` and `pilot-batteries-register-desktop.png` must be produced.
- Before committing Markdown, confirm `frontend/node_modules/.bin/prettier` is available, run `make -o install format-markdown FILES="<exact changed Markdown paths>"` from the repository root, review the changed files, and run `git diff --check` and `git diff --cached --check`.

## One-time manual verification

Inspect the regenerated `pilot-battery-record-desktop.png`: the battery details, health summary, saved charge, retired state, and no charge action must be visible and readable, and the image must not include account identity or credentials.

## Acceptance criteria

- `make user-guide` passes the `PILOT: retire a charged guide battery` scenario and produces `pilot-battery-record-desktop.png`.
- The capture stays within the viewport contract and covers the described content with the current privacy rules.
- The capture inventory, guide mapping, and authored references stay consistent.
- Markdown formatting and whitespace checks pass, and the implementation diff changes only the declared paths.

## Optional: Specification changes

None.
