# Dev-T55. Restore the ADMIN JSON merge preview guide capture identity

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

`make user-guide` fails the ADMIN `preview JSON Merge and Replace` scenario at the `admin-json-merge-preview` capture because the capture region does not contain its expected task identity, the "Validated merge preview" heading. Restore the capture so the preview heading and the preview content fall inside the captured region.

### Source

Source: Run `Compliance-07-20261227-2211`, report `## Findings` entry 4, at revision `610c2cb2d0b8af59cdb0ff866aad283246d25d66`: the documented command `FLIGHTLOG_BROWSER_EVIDENCE_DIR=... make user-guide` failed with `ADMIN: preview JSON Merge and Replace: FAIL — The admin-json-merge-preview capture region did not contain its expected synthetic task identity.`. `frontend/tools/browser-check.mjs:1054-1060` declares `admin-json-merge-preview` with `scope: "workspace"` and `target: ".backup-import .preview-result"`; `frontend/tools/browser-check.mjs:37180` captures it with identity `"Validated merge preview"`; `frontend/tools/browser-check.mjs:1651-1655` throws the quoted identity error; `frontend/tools/browser-check.mjs:11081-11099` builds the workspace text clip over the viewport; `frontend/tools/browser-check.mjs:11041-11057` scrolls the target into view; `frontend/src/features/dataTransfer/DataTransferView.vue:336-337` renders the preview section and its `Validated {{ mode }} preview` heading; `frontend/src/features/dataTransfer/DataTransferView.vue:430-431` lists the 13 preview collection rows.

## Scope and contract

- Make the `admin-json-merge-preview` capture contain its expected "Validated merge preview" identity and the described preview content inside the captured region at the current Data transfer layout.
- Keep the identity assertion, the privacy guards, the capture name, the route, the role mapping, and the `admin-json-replace-preview` behavior unchanged. Do not silence the assertion.
- Keep the capture inventory, `GUIDE_CAPTURE_MAP`, and the authored guide references consistent; update author alt text only when the captured content changes.
- Do not edit application code or tests outside the declared paths.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T55.md`
- `harness/tickets/done/Dev-T55.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`
- `docs/user-guide-content/admin.md` (only if the authored capture alt text must change)

These paths are exact declarable paths in `harness/gates/commit-scope.java:54` and `harness/gates/commit-scope.java:65-67`.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- Add or extend a `frontend/tools/user-guide.node-test.mjs` case that fails when the merge preview capture region omits its expected identity and passes when it contains it.
- Run `cd frontend && node --test tools/user-guide.node-test.mjs`; all tests must pass.
- Run `FLIGHTLOG_BROWSER_EVIDENCE_DIR=<fresh access-controlled directory> make user-guide` from the repository root; `ADMIN: preview JSON Merge and Replace` must pass and `admin-json-merge-preview.png` and `admin-json-replace-preview.png` must be produced.
- Before committing Markdown, confirm `frontend/node_modules/.bin/prettier` is available, run `make -o install format-markdown FILES="<exact changed Markdown paths>"` from the repository root, review the changed files, and run `git diff --check` and `git diff --cached --check`.

## One-time manual verification

Inspect the regenerated `admin-json-merge-preview.png`: the merge preview heading, the exact collection counts, and the Import merge and Cancel controls must be visible and readable, and no credentials or real account identity may appear.

## Acceptance criteria

- `make user-guide` passes the `ADMIN: preview JSON Merge and Replace` scenario and produces both JSON preview captures.
- The merge preview capture keeps its expected identity check and privacy coverage, and shows the preview heading and counts.
- The capture inventory, guide mapping, and authored references stay consistent.
- Markdown formatting and whitespace checks pass, and the implementation diff changes only the declared paths.

## Optional: Specification changes

None.
