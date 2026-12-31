# Workspace Guide Capture Viewport Sizing

A tall workspace guide capture can push its task-identity heading outside the visible capture clip unless the viewport is sized for the complete target and restored in `finally`.

## What Happened

In FlightLog Dev-T55 run `Dev-T55-20261228-1554`, the `ADMIN` `preview JSON Merge and Replace` scenario captured `admin-json-merge-preview` at the baseline `1280x900` viewport. `frontend/tools/browser-check.mjs:11159-11210` scrolls a tall target's bottom to `viewport.height - 10` and clips the workspace text region at `viewport.height`, so the `Validated merge preview` heading at the top of `.backup-import .preview-result` fell outside the visible clip. The fix raises the viewport to `1280x1400` before both JSON preview captures and restores `1280x900` in a `finally` block (`frontend/tools/browser-check.mjs:38591-38691`), following the existing `ADMIN` `retire a charged battery` pattern. The retained guide run `harness/runs/Dev-T55-20261228-1554/evidence/evaluator-1/make-user-guide.log` (exit 2 only for the open Dev-T54 `PILOT: retire a charged guide battery` scenario) reports `ADMIN: preview JSON Merge and Replace: PASS` with no `admin-json-merge-preview` capture identity error. The pre-fix identity failure was reported by Compliance-07 run `Compliance-07-20261227-2211` without a retained log in the Dev-T55 run folder. The new source test at `frontend/tools/user-guide.node-test.mjs:2124-2232` pins the viewport raise before the merge capture, both preview captures before the restore, the restore inside the `finally` block, and the exact capture metadata; its pre-fix failure was reproduced at `harness/runs/Dev-T55-20261228-1554/evidence/evaluator-1/pre-fix-user-guide-test-reproduction.log` (exit 1). Evaluator pass 1 verified the candidate and the `finally` block match detail.

## Takeaway

When a `workspace` capture's task-identity text sits at the top of a tall target, raise the browser viewport for the complete target before the capture and restore the baseline viewport in a `finally` block, following the existing `setBrowserViewport(cdp, 1280, 1400, signal)` pattern. Pin raise-before-capture, both-captures-before-restore, the restore inside a `finally` block, and the unchanged capture metadata with a source test; capture-inventory and metadata tests alone do not cover the viewport lifecycle. A plain restore-index check would also pass when the restore sits on the happy path, so match the `finally` block explicitly.

## History

- 2026-12-28 (FlightLog/Dev-T55, run `Dev-T55-20261228-1554`, Implementor candidate verified by Evaluator pass 1, Orchestrator persisted): initial.
