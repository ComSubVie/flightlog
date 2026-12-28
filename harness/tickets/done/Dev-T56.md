# Dev-T56. Fit the VIEWER battery record guide capture within the viewport

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "docs/user-guide-content/viewer.md",
    "frontend/tools/browser-check.mjs",
    "frontend/tools/user-guide.node-test.mjs"
  ],
  "checks": []
}
```

## Intent

`make user-guide` fails the VIEWER `browse, back navigation, and read-only controls` scenario when it captures `viewer-battery-record-desktop`. The safe-scope capture region is the union of four crop elements from the detail heading through the charge list. That union is taller than the visible viewport at the current battery detail layout, so `captureGeometry` rejects the clip after the scenario passes its synthetic comment, read-only, and battery health assertions. Frame the VIEWER battery record capture so the described content (battery details, health summary and charts, and permitted charge history) stays visible and readable within the capture contract, so the VIEWER scenario passes.

This ticket is a blocking child for Dev-T53 (`harness/tickets/Dev-T53.md`, moved to `harness/tickets/done/Dev-T53.md` after closeout). The affected parent requirement is Dev-T53's acceptance criterion `VIEWER: browse, back navigation, and read-only controls: PASS`, which stays blocked until this capture repair is accepted and merged back into the paused Dev-T53 branch. Dev-T53 was checkpointed at `19fa7d1fe7aee49190e4a077a731ff37e582971c` before this ticket was authored. Do not change Dev-T53, its plan row, or its status.

### Source

Source: Run `Dev-T53-20261228-1408`, report `harness/runs/Dev-T53-20261228-1408/evaluation-1.md` `## Findings` F1 (`:80-89`) and owner decision `harness/runs/Dev-T53-20261228-1408/human-acceptance.md` Part B row 1 (`:24`, option A: "A - create new ticket to cover this, implement it and finish up Dev-T53 afterwards."), at revision `19fa7d1fe7aee49190e4a077a731ff37e582971c`: `harness/runs/Dev-T53-20261228-1408/evidence/make-user-guide.log:38` reports `VIEWER: browse, back navigation, and read-only controls: FAIL — The guide screenshot area was unavailable or outside the visible application workspace.` and `:96` lists that scenario among the failed scenarios (exit 2); `frontend/tools/browser-check.mjs:1396-1404` declares `viewer-battery-record-desktop` with `role: "VIEWER"`, `route: "/batteries/:id"`, `scenario: "permitted charged battery record"`, `scope: "safe"`, `target: ".charge-list"`, `crop: [".detail-heading", ".detail-grid", ".battery-detail-health", ".charge-list"]`, and `guides: ["viewer"]`; `frontend/tools/browser-check.mjs:32044` captures it with `setup.guideBatteryName`; `frontend/tools/browser-check.mjs:11077-11082` computes the safe-scope region bounds as the crop union, `:11130-11135` returns that union as the probe `workspace`, and `:1426-1467` (`captureGeometry`) throws the quoted error when the safe clip does not fit the viewport; `frontend/tools/browser-check.mjs:10709-10862` (`captureDocumentRegions`) composes discontiguous `documentRegionCapture` tiles and scans each written region, selected at `:11229-11237`; `frontend/tools/browser-check.mjs:1213-1221` is the sibling `pilot-battery-record-desktop` crop union named by `harness/tickets/Dev-T54.md` (moved to `harness/tickets/done/Dev-T54.md` after closeout); `frontend/src/features/resources/ResourceDetailView.vue:11`, `:112`, `:134-160`, and `:344-349` render the battery detail heading, detail grid, health charts, and charge list; `frontend/tools/user-guide.node-test.mjs:1013`, `:1345-1347`, `:1388`, `:1910`, `:1982`, `:2046-2070`, and `:5408-5416` hold the exact inventory, discontiguous-region, role-mapping, and VIEWER alt-text expectations; `docs/user-guide-content/viewer.md:35` holds the authored `viewer-battery-record-desktop` reference; `harness/gates/commit-scope.java:56`, `:65`, and `:67` list the three declarable implementation paths. A run folder cited under `harness/runs/` may later move to `harness/archive/runs/<run-id>/`; resolve the same run-folder basename there when the active path is absent.

## Scope and contract

- Blocking relationship: this is a blocking child of Dev-T53 (`harness/tickets/Dev-T53.md`, moved to `harness/tickets/done/Dev-T53.md` after closeout). Dev-T53 depends on this capture repair for its `VIEWER: browse, back navigation, and read-only controls: PASS` acceptance criterion. Do not edit the parent ticket, its plan row, or its status.
- Change only the `viewer-battery-record-desktop` capture framing so its described content (battery details, health summary and charts, and saved charge history) is captured within the viewport contract, for example by splitting the region into a discontiguous safe-scope capture (a `crop` list with `documentRegionCapture: true`) or narrowing it to the task content. Keep the whole written image inside the viewport at capture time.
- Keep the capture name, role `VIEWER`, route `/batteries/:id`, scenario `permitted charged battery record`, `guides: ["viewer"]`, privacy scope rules, and the identity assertion `capture("viewer-battery-record-desktop", setup.guideBatteryName)` unchanged. Do not silence, weaken, or bypass `assertSafeCaptureText`, the forbidden credential checks, or the forbidden identity checks.
- Keep the privacy coverage of the written region intact. Every written tile and any padding must stay inside its privacy text scan; do not add padding without widening the privacy scan to cover the written pixels. Do not widen the safe-scope crop to cover content the task does not describe, such as account chrome, the sidebar, or unrelated sections.
- Keep the capture inventory, `GUIDE_CAPTURE_MAP`, and the authored guide references consistent. Keep the `viewer-battery-record-desktop` reference position and count in `docs/user-guide-content/viewer.md` unchanged unless the authored alt text must follow a changed image set; when it changes, describe only the visible content.
- Keep the VIEWER scenario assertions that already reach the capture unchanged, including the synthetic charge entry and cell voltages, the read-only checks, the battery health summary cell, and the battery health state checks. Keep all other capture definitions and scenario steps unchanged.
- Open Dev-T54 and Dev-T55 also touch `frontend/tools/browser-check.mjs` and `frontend/tools/user-guide.node-test.mjs`. Implement this ticket without overlapping uncommitted edits with those tickets, and do not change their scope. While Dev-T54 or Dev-T55 remains open, `make user-guide` can still fail on their separately ticketed scenarios and leave `docs/user-guide/` unchanged; this ticket accepts only the VIEWER `browse, back navigation, and read-only controls` scenario, not a complete guide-set replacement.
- Do not edit application code or tests outside the declared paths. Do not stage or commit `docs/user-guide/`.
- Prerequisites: None for the capture repair. The `make user-guide` integration check needs no prestarted services, local Chrome, and the local `.env` bootstrap administrator configuration documented in `README.md`.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T56.md`
- `harness/tickets/done/Dev-T56.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `docs/user-guide-content/viewer.md` (only if the authored capture alt text must change)
- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`

These paths are exact declarable paths in `harness/gates/commit-scope.java:56` and `harness/gates/commit-scope.java:65-67`.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- Update the `capture inventory is deterministic and role-specific Airfields views stay separate` test in `frontend/tools/user-guide.node-test.mjs` (`:1013`) so its exact `scope: "safe"` expectation at `:1345-1347` lists the new `viewer-battery-record-desktop` crop in inventory order and in the same string or padded-entry shape as the definition. Leave every other expected entry, inventory name, role, route, scenario, and guide mapping unchanged.
- Update the `every retained and new guide capture keeps its independently specified role, route, task and guide mapping` test (`:1910`): add `viewer-battery-record-desktop` to the `privacyCrops` map (`:2046-2070`) with its exact new crop, keep the complete role, route, scenario, and guide mapping row at `:1982` unchanged, and keep the single-reference and useful-alt-text assertions passing, including the VIEWER alt check at `:5408-5416` (`battery details`, `(permitted )?charge history`, and no `audit`).
- Extend the `ADMIN fixed-dialog and PILOT/VIEWER discontiguous-region captures keep deterministic field, highlight-clearance, and ordering guarantees` test (`:1388`) to assert the exact `viewer-battery-record-desktop` metadata that the implementation chooses (`scope: "safe"`, `target`, `crop`, `documentRegionCapture` when present, `role: "VIEWER"`, `route: "/batteries/:id"`, `scenario: "permitted charged battery record"`, `guides: ["viewer"]`). The metadata assertion must fail against the pre-fix four-element crop union definition. Keep the existing capture assertions unchanged and passing.
- Keep the existing privacy and capture-text guard tests passing, including `guide privacy rejects exact configured identities and secrets without treating role names as accounts`, `capture text collection follows rendered adjacency and inspects visible live control text`, and the four `safe-scope capture preflight` tests.
- From `frontend/`, run `node --test tools/user-guide.node-test.mjs`; all tests must pass.

Standard project checks:

- Frontend change: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`; all must pass. `npm test` includes `tools/user-guide.node-test.mjs`. The tool-managed check runs these automatic frontend checks.
- Markdown change: confirm the repository-local `frontend/node_modules/.bin/prettier` is available. The tool-managed check formats and checks the changed `docs/user-guide-content/viewer.md` path automatically; require both formatting logs to exit 0. Run `git diff --check` and `git diff --cached --check`; both must pass.
- Guide-generation integration check: from the repository root, run `make user-guide` with no prestarted services and the local `.env` bootstrap administrator configuration. Confirm the output reports `VIEWER: browse, back navigation, and read-only controls: PASS` and reports no `viewer-battery-record-desktop` capture geometry error. While Dev-T54 or Dev-T55 remains open, the command can still exit nonzero on their separately ticketed scenarios and leave `docs/user-guide/` unchanged; record those failures separately and do not attribute them to this ticket. `make user-guide` is not listed in `Execution profile.checks` while those related tickets remain open because it can still exit nonzero for their scenarios; the automatic frontend tests cover the durable regressions. After Dev-T54 and Dev-T55 are resolved, rerun `make user-guide` and confirm it exits 0, produces the complete guide set, and writes `docs/user-guide/viewer-battery-record-desktop.png`. Do not stage or commit `docs/user-guide/`.
- If retained browser diagnostics are needed, use `FLIGHTLOG_BROWSER_EVIDENCE_DIR=<fresh access-controlled absolute directory> make user-guide` as documented in `README.md`; that variable is optional and cannot replace the required `make user-guide` run.
- Confirm the implementation diff changes only the declared paths with `git diff --name-only`.

## One-time manual verification

After Dev-T54 and Dev-T55 are resolved and `make user-guide` exits 0, inspect `docs/user-guide/viewer-battery-record-desktop.png`. The battery details, health summary and charts, and the saved synthetic charge entry must be visible and readable, and the image must not show credentials or a non-synthetic identity. While either ticket remains open, record this inspection as deferred; if this ticket closes first, name the remaining open guide-capture ticket in the handoff so it owns the deferred check, and do not claim the inspection is verified.

## Acceptance criteria

- The `viewer-battery-record-desktop` capture is framed so its described content (battery details, health summary and charts, and permitted charge history) is captured within the viewport contract under safe privacy scope, without widening the crop to unrelated content.
- `make user-guide` reports `VIEWER: browse, back navigation, and read-only controls: PASS` without the `viewer-battery-record-desktop` capture geometry error. Failures limited to still-open Dev-T54 or Dev-T55 scenarios are recorded separately and not attributed to this ticket. Once both tickets resolve, `make user-guide` exits 0 and produces the complete guide set including `docs/user-guide/viewer-battery-record-desktop.png`.
- The capture keeps its name, role `VIEWER`, route `/batteries/:id`, scenario `permitted charged battery record`, `guides: ["viewer"]`, identity assertion `capture("viewer-battery-record-desktop", setup.guideBatteryName)`, privacy scope rules, and privacy guards. The capture inventory, `GUIDE_CAPTURE_MAP`, and authored guide references stay consistent; the `docs/user-guide-content/viewer.md` alt text changes only if the captured image content changes.
- The updated `frontend/tools/user-guide.node-test.mjs` exact-inventory, privacy crop, discontiguous-region metadata assertion (including the assertion that fails against the pre-fix definition), and role-mapping assertions pass, and the existing privacy and capture-text guard tests still pass.
- Frontend typecheck, tests, build, Markdown formatting, and whitespace checks pass, and the implementation diff changes only the declared paths.

## Optional: Specification changes

None.
