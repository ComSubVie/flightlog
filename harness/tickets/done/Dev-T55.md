# Dev-T55. Restore the ADMIN JSON merge preview guide capture identity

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

Source: Run `Compliance-07-20261227-2211`, report `## Findings` entry 4, at revision `610c2cb2d0b8af59cdb0ff866aad283246d25d66`: the documented command `FLIGHTLOG_BROWSER_EVIDENCE_DIR=... make user-guide` failed with `ADMIN: preview JSON Merge and Replace: FAIL — The admin-json-merge-preview capture region did not contain its expected synthetic task identity.`. `frontend/tools/browser-check.mjs:1054-1060` declares `admin-json-merge-preview` with `scope: "workspace"` and `target: ".backup-import .preview-result"`; `frontend/tools/browser-check.mjs:37180` captures it with identity `"Validated merge preview"`; `frontend/tools/browser-check.mjs:1648-1652` throws the quoted identity error; `frontend/tools/browser-check.mjs:11081-11102` builds the workspace text clip over the viewport; `frontend/tools/browser-check.mjs:11041-11057` scrolls the target into view; `frontend/src/features/dataTransfer/DataTransferView.vue:336-337` renders the preview section and its `Validated {{ mode }} preview` heading; `frontend/src/features/dataTransfer/DataTransferView.vue:430-431` lists the 13 preview collection rows.

## Scope and contract

- In the `ADMIN` `preview JSON Merge and Replace` scenario in `frontend/tools/browser-check.mjs`, raise the browser viewport to `1280x1400` before the `admin-json-merge-preview` capture, keep that viewport through both JSON preview captures, and restore `1280x900` in a `finally` block. Follow the existing `ADMIN` `retire a charged battery` scenario pattern that uses `setBrowserViewport(cdp, 1280, 1400, signal)` and restores `1280x900` in `finally`. The taller viewport fits the complete preview result, including its heading, 13 collection rows, and action controls, inside the workspace capture.
- Keep the `admin-json-merge-preview` and `admin-json-replace-preview` capture definitions and calls unchanged: both remain `scope: "workspace"` with `target: ".backup-import .preview-result"` and no `crop` or `documentRegionCapture`; keep role `ADMIN`, route `/data-transfer`, scenarios `JSON merge preview` and `JSON replace preview`, guides `["admin"]`, capture names, identity strings `"Validated merge preview"` and `"Validated replace preview"`, identity assertions, and privacy guards unchanged. Do not silence, weaken, or bypass an assertion or guard.
- Keep the existing merge and replace preview behavior unchanged: the merge preview makes no import request before Cancel, the replace preview keeps Confirm replacement disabled before separate confirmation and makes no import request before Cancel, and Cancel closes each preview.
- Do not edit application code, other capture definitions, `CAPTURE_INVENTORY`, `GUIDE_CAPTURE_MAP`, `docs/user-guide-content/admin.md`, generated `docs/user-guide/`, or tests outside the declared paths. The existing workspace alt text still describes both taller screenshots.
- Dev-T52, Dev-T53, and Dev-T56 are done. Open Dev-T54 shares `frontend/tools/browser-check.mjs` and `frontend/tools/user-guide.node-test.mjs`. Implement this ticket without overlapping uncommitted edits with Dev-T54. While Dev-T54 remains open, `make user-guide` can still fail the `PILOT: retire a charged guide battery` scenario and leave `docs/user-guide/` unchanged; this ticket accepts only the ADMIN preview scenario and not a complete guide-set replacement.
- Prerequisites: None for the viewport repair. The `make user-guide` integration check needs no prestarted services, local Chrome, and the local `.env` bootstrap administrator configuration documented in `README.md`.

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

These paths are exact declarable paths in `harness/gates/commit-scope.java:65-67`.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- Add a focused test in `frontend/tools/user-guide.node-test.mjs`, for example named `ADMIN JSON preview captures fit inside the taller guide viewport and restore the baseline viewport`, that reads `frontend/tools/browser-check.mjs` and extracts the `ADMIN` `preview JSON Merge and Replace` scenario through the next `ADMIN` `backup-replace-ui` scenario. Assert that `await setBrowserViewport(cdp, 1280, 1400, signal);` appears before `capture("admin-json-merge-preview", "Validated merge preview")`, that both preview capture calls appear before `await setBrowserViewport(cdp, 1280, 900, signal);`, and that the `1280x900` restore appears inside a `finally` block. Assert that both preview captures keep their exact metadata (`scope: "workspace"`, `target: ".backup-import .preview-result"`, no `crop` or `documentRegionCapture`, `role: "ADMIN"`, `route: "/data-transfer"`, scenarios `JSON merge preview` and `JSON replace preview`, `guides: ["admin"]`). This source assertion must fail against the pre-fix scenario because neither viewport command exists there.
- Keep the existing capture inventory, role/route/scenario/guide mapping, and authored guide reference assertions unchanged and passing. No capture definition, `CAPTURE_INVENTORY`, or `GUIDE_CAPTURE_MAP` expectation changes in this repair.
- Keep the existing privacy, capture-text, and safe-scope preflight guard tests passing.
- From `frontend/`, run `node --test tools/user-guide.node-test.mjs`; all tests must pass.

Standard project checks:

- Frontend change: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`; all must pass. `npm test` includes `tools/user-guide.node-test.mjs`. The tool-managed check runs these automatic frontend checks.
- Guide-generation integration check: from the repository root, run `make user-guide` with no prestarted services and the local `.env` bootstrap administrator configuration. Confirm the output reports `ADMIN: preview JSON Merge and Replace: PASS` and no `admin-json-merge-preview` capture identity error. While Dev-T54 remains open, the command can still exit nonzero on its separately ticketed `PILOT: retire a charged guide battery` scenario and leave `docs/user-guide/` unchanged; record that failure separately and do not attribute it to this ticket. `make user-guide` is not listed in `Execution profile.checks` while Dev-T54 remains open because it can still exit nonzero for that scenario; the automatic frontend tests cover the durable regression. After Dev-T54 is resolved, rerun `make user-guide` and confirm it exits 0, produces the complete guide set, and writes `docs/user-guide/admin-json-merge-preview.png` and `docs/user-guide/admin-json-replace-preview.png`. Do not stage or commit `docs/user-guide/`.
- If retained browser diagnostics are needed, use `FLIGHTLOG_BROWSER_EVIDENCE_DIR=<fresh access-controlled absolute directory> make user-guide` as documented in `README.md`; that variable is optional and cannot replace the required `make user-guide` run.
- No Markdown files change, so Markdown formatting does not apply. Run `git diff --check` and `git diff --cached --check`; both must pass.
- Confirm the implementation diff changes only the declared paths with `git diff --name-only`.

## One-time manual verification

After Dev-T54 is resolved and `make user-guide` exits 0, inspect `docs/user-guide/admin-json-merge-preview.png` and `docs/user-guide/admin-json-replace-preview.png`. The merge image must show the readable `Validated merge preview` heading, the exact collection counts, and the Import merge and Cancel controls. The replace image must show the readable `Validated replace preview` heading, the exact collection counts, the destructive warning, and the Confirm replacement and Cancel controls. Neither image may show credentials or a real account identity. While Dev-T54 remains open, record this inspection as deferred; if this ticket closes first, name the remaining open guide-capture ticket Dev-T54 in the handoff so it owns the deferred check, and do not claim the inspection is verified.

## Acceptance criteria

- The `ADMIN` `preview JSON Merge and Replace` scenario raises the browser viewport to `1280x1400` before both JSON preview captures and restores `1280x900` in a `finally` block, so the merge preview heading and the complete preview content fit inside the captured workspace.
- `make user-guide` reports `ADMIN: preview JSON Merge and Replace: PASS` without the `admin-json-merge-preview` identity error. While Dev-T54 remains open, its `PILOT: retire a charged guide battery` failure is recorded separately and not attributed to this ticket. Once Dev-T54 resolves, `make user-guide` exits 0 and produces the complete guide set.
- The `admin-json-merge-preview` and `admin-json-replace-preview` capture definitions, capture names, identity assertions, privacy guards, guide mapping, and merge and replace preview behavior remain unchanged.
- The new `frontend/tools/user-guide.node-test.mjs` viewport and restore assertions pass, including failing against the pre-fix scenario that has no viewport commands; the existing inventory, mapping, privacy, and capture-text guard tests still pass.
- Frontend typecheck, tests, build, and whitespace checks pass, and the implementation diff changes only the declared paths.

## Optional: Specification changes

None.
