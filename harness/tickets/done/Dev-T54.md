# Dev-T54. Fit the PILOT battery record guide capture within the viewport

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

`make user-guide` fails the PILOT `retire a charged guide battery` scenario when it captures `pilot-battery-record-desktop`. The safe-scope capture region is the union of the four crop elements from the detail heading through the charge list. That union is taller than the visible viewport at the current battery detail layout, so `captureGeometry` rejects the clip. Frame the PILOT battery record capture so the described content stays visible and readable within the capture contract.

### Source

Source: Run `Compliance-07-20261227-2211`, report `## Findings` entry 3, at revision `610c2cb2d0b8af59cdb0ff866aad283246d25d66`: the documented command `FLIGHTLOG_BROWSER_EVIDENCE_DIR=... make user-guide` failed with `PILOT: retire a charged guide battery: FAIL — The guide screenshot area was unavailable or outside the visible application workspace.`. `frontend/tools/browser-check.mjs:1213-1221` declares `pilot-battery-record-desktop` with `scope: "safe"`, `target: ".charge-list"`, and `crop: [".detail-heading", ".detail-grid", ".battery-detail-health", ".charge-list"]`; `frontend/tools/browser-check.mjs:30835` captures it; `frontend/tools/browser-check.mjs:1439-1445` derives the safe clip from `workspace`, and `frontend/tools/browser-check.mjs:1454-1464` throws the quoted error when the clip does not fit the viewport; `frontend/tools/browser-check.mjs:11090-11096` derives the safe text region from the crop union; `frontend/src/features/resources/ResourceDetailView.vue:134-145` renders the battery health charts section between the detail grid and the charge list.

## Scope and contract

- Change the `pilot-battery-record-desktop` capture to a discontiguous safe-scope capture by adding `documentRegionCapture: true` to its `CAPTURE_INVENTORY` entry. Keep `scope: "safe"`, `target: ".charge-list"`, and `crop: [".detail-heading", ".detail-grid", ".battery-detail-health", ".charge-list"]`. This composes the heading, detail grid, health charts, and charge list as separate viewport-checked tiles instead of one crop union that exceeds the viewport. Match the completed sibling repair for `viewer-battery-record-desktop`.
- Keep the capture name, role `PILOT`, route `/batteries/:id`, scenario `battery charge and retirement`, `guides: ["pilot"]`, capture call `capture("pilot-battery-record-desktop", setup.guideBatteryName)`, identity assertion, and privacy guards unchanged. Do not silence, weaken, or bypass `assertSafeCaptureText`, the forbidden credential checks, or the forbidden identity checks.
- Keep zero padding and scale 1 for all four crop entries so each written tile stays inside its element-root privacy-text scan. Do not add padding without widening the privacy scan to cover the written pixels. Do not widen the crop to cover account chrome, the sidebar, or content the task does not describe.
- Keep the `PILOT` `retire a charged guide battery` scenario steps and assertions that reach the capture unchanged, including the retired register row, the absent Record charge control, the battery detail health summary, and the battery health chart state. Keep the `pilot-batteries-register-desktop`, `pilot-maintenance-form`, `pilot-comment-form`, `pilot-maintenance-note-form`, `pilot-maintenance-record-desktop`, and `viewer-battery-record-desktop` capture definitions and scenario steps unchanged.
- Keep the single `pilot-battery-record-desktop` reference position in `docs/user-guide-content/pilot.md` unchanged. Replace its alt text `PILOT battery workspace showing its health summary and charts, saved charge history, and retired state without a charge action.` with `PILOT battery record context showing the battery details, health summary and charts, saved charge history, and retired state without a charge action.` so the authored text describes the composed task regions.
- Keep `CAPTURE_INVENTORY` order and `GUIDE_CAPTURE_MAP` unchanged. Dev-T52, Dev-T53, and Dev-T56 are done. Open Dev-T55 shares `frontend/tools/browser-check.mjs` and `frontend/tools/user-guide.node-test.mjs`. Implement this ticket without overlapping uncommitted edits with Dev-T55. While Dev-T55 remains open, `make user-guide` can still fail the ADMIN `preview JSON Merge and Replace` scenario and leave `docs/user-guide/` unchanged; this ticket accepts only the PILOT `retire a charged guide battery` scenario and not a complete guide-set replacement.
- Do not edit application code or tests outside the declared paths. Do not stage or commit `docs/user-guide/`.
- Prerequisites: None for the capture repair. The `make user-guide` integration check needs no prestarted services, local Chrome, and the local `.env` bootstrap administrator configuration documented in `README.md`.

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

- `docs/user-guide-content/pilot.md`
- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`

These paths are exact declarable paths in `harness/gates/commit-scope.java:55` and `harness/gates/commit-scope.java:65-67`.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- Extend the `ADMIN fixed-dialog and PILOT/VIEWER discontiguous-region captures keep deterministic field, highlight-clearance, and ordering guarantees` test in `frontend/tools/user-guide.node-test.mjs` to assert the exact `pilot-battery-record-desktop` metadata (`scope: "safe"`, `target: ".charge-list"`, `crop: [".detail-heading", ".detail-grid", ".battery-detail-health", ".charge-list"]`, `documentRegionCapture: true`, `role: "PILOT"`, `route: "/batteries/:id"`, `scenario: "battery charge and retirement"`, `guides: ["pilot"]`). This metadata assertion must fail against the pre-fix crop-union definition where `documentRegionCapture` is absent. Keep the existing `pilot-maintenance-form`, `viewer-battery-record-desktop`, and other capture assertions unchanged and passing.
- Update the `every retained and new guide capture keeps its independently specified role, route, task and guide mapping` test in `frontend/tools/user-guide.node-test.mjs`: add `pilot-battery-record-desktop` to the `privacyCrops` map with crop `[".detail-heading", ".detail-grid", ".battery-detail-health", ".charge-list"]`. Keep the complete role, route, scenario, and guide mapping row unchanged, and keep the single-reference and useful-alt-text assertions passing.
- The existing `capture inventory is deterministic and role-specific Airfields views stay separate` exact safe-scope expectation for `pilot-battery-record-desktop` keeps the same four crop selectors and must pass unchanged; adding `documentRegionCapture` does not change the crop list.
- Keep the existing privacy and capture-text guard tests passing, including `guide privacy rejects exact configured identities and secrets without treating role names as accounts`, `capture text collection follows rendered adjacency and inspects visible live control text`, and the four `safe-scope capture preflight` tests.
- From `frontend/`, run `node --test tools/user-guide.node-test.mjs`; all tests must pass.

Standard project checks:

- Frontend change: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`; all must pass. `npm test` includes `tools/user-guide.node-test.mjs`. The tool-managed check runs these automatic frontend checks.
- Markdown change: confirm the repository-local `frontend/node_modules/.bin/prettier` is available. The tool-managed check formats and checks the changed `docs/user-guide-content/pilot.md` path automatically; require both formatting logs to exit 0. Run `git diff --check` and `git diff --cached --check`; both must pass.
- Guide-generation integration check: from the repository root, run `make user-guide` with no prestarted services and the local `.env` bootstrap administrator configuration. Confirm the output reports `PILOT: retire a charged guide battery: PASS` and no `pilot-battery-record-desktop` capture geometry error. While Dev-T55 remains open, the command can still exit nonzero on its separately ticketed `ADMIN: preview JSON Merge and Replace` scenario and leave `docs/user-guide/` unchanged; record that failure separately and do not attribute it to this ticket. `make user-guide` is not listed in `Execution profile.checks` while Dev-T55 remains open because it can still exit nonzero for that scenario; the automatic frontend tests cover the durable regression. After Dev-T55 is resolved, rerun `make user-guide` and confirm it exits 0, produces the complete guide set, and writes `docs/user-guide/pilot-battery-record-desktop.png` and `docs/user-guide/pilot-batteries-register-desktop.png`. Do not stage or commit `docs/user-guide/`.
- If retained browser diagnostics are needed, use `FLIGHTLOG_BROWSER_EVIDENCE_DIR=<fresh access-controlled absolute directory> make user-guide` as documented in `README.md`; that variable is optional and cannot replace the required `make user-guide` run.
- Confirm the implementation diff changes only the declared paths with `git diff --name-only`.

## One-time manual verification

After Dev-T55 is resolved and `make user-guide` exits 0, inspect `docs/user-guide/pilot-battery-record-desktop.png`. The battery details, health summary and charts, saved charge history, retired state, and absence of a charge action must be visible and readable, and the image must not show credentials or a non-synthetic identity. While Dev-T55 remains open, record this inspection as deferred; if this ticket closes first, name the remaining open guide-capture ticket Dev-T55 in the handoff so it owns the deferred check, and do not claim the inspection is verified.

## Acceptance criteria

- The `pilot-battery-record-desktop` capture uses `documentRegionCapture: true` with its existing safe-scope target and four crop selectors, so the heading, detail grid, health charts, and charge list become viewport-checked tiles and the capture covers the described content with the current privacy rules.
- `make user-guide` reports `PILOT: retire a charged guide battery: PASS` without the `pilot-battery-record-desktop` capture geometry error. While Dev-T55 remains open, its ADMIN preview failure is recorded separately and not attributed to this ticket. Once Dev-T55 resolves, `make user-guide` exits 0 and produces the complete guide set.
- The capture keeps its name, role `PILOT`, route `/batteries/:id`, scenario `battery charge and retirement`, `guides: ["pilot"]`, capture call `capture("pilot-battery-record-desktop", setup.guideBatteryName)`, identity assertion, privacy guards, and zero-padding tile behavior. Other capture definitions and PILOT scenario steps remain unchanged.
- The updated `pilot-battery-record-desktop` alt text describes the composed record context, its single reference in `docs/user-guide-content/pilot.md` remains in place, and `CAPTURE_INVENTORY` order and `GUIDE_CAPTURE_MAP` remain unchanged.
- The updated `frontend/tools/user-guide.node-test.mjs` privacy crop and metadata assertions pass, including the metadata assertion that fails against the pre-fix definition without `documentRegionCapture`; existing inventory, mapping, privacy, and capture-text guard tests still pass.
- Frontend typecheck, tests, build, Markdown formatting, and whitespace checks pass, and the implementation diff changes only the declared paths.

## Optional: Specification changes

None.
