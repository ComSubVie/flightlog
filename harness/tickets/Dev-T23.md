# Dev-T23. Inspect the whole captured region of safe-scope guide screenshots

Draft from Compliance-07-20261202-0338: refined for implementation

## Intent

For `safe`-scope guide screenshots, the generator writes an image of the bounding box around all crop elements, but its pre-capture privacy check reads text only from the crop elements themselves. Visible text between or beside those elements, or in a teleported overlay, can be captured without being inspected. In this run, `admin-maintenance-record.png` shows the configured bootstrap username as an audit actor in the uninspected Audit history column, although that capture is not one of the six full-application captures for which Dev-T3 allows the bootstrap identity. The privacy check must cover the exact region written to each safe-scope image.

Source: Compliance-07-20261202-0338, report `## Findings` entry 3, at revision `04875f6fd858c6dfa584488426089865958a9ff5`: `frontend/tools/browser-check.mjs:6417-6422` set the safe-scope `regionBounds` to the min/max union of all `cropBounds`; `frontend/tools/browser-check.mjs:6441-6443` set `captureRoots` to `scope === "safe" ? cropElements`, so `collectVisibleCaptureText` (`:1546`) reads only crop-element text; `frontend/tools/browser-check.mjs:883-894` crop `admin-maintenance-record` to `".maintenance-list"` and `".detail-lower-grid > section:first-child .activity-list"` (the Comments column only); `frontend/tools/browser-check.mjs:826-834` crop `admin-battery-record` to `".detail-heading .status-chip"`, `".detail-grid"`, `".charge-list"`, while the generated image also shows the uninspected title, Manage this battery, and Recorded flights sections; `frontend/tools/browser-check.mjs:1520-1535` (`createCapturePrivacyArguments`) forbid the bootstrap username for every capture except the `FULL_APPLICATION_CAPTURE_NAMES` at `:695-702`; the generated `admin-maintenance-record.png` shows "Audit history", "Model Created", "Model created · <configured bootstrap username>" in its right column (value redacted here; a boolean check in this run confirmed that the shown audit actor equals the configured bootstrap username, and no value or credential was printed); `harness/tickets/done/Dev-T2.md:92` says "Before each screenshot is written, assert through the existing browser DOM helper that the actual capture region contains the expected synthetic record/task identity and excludes configured bootstrap usernames"; `harness/tickets/done/Dev-T2.md:91` requires that "the capture region excludes account chrome and configured/non-synthetic account identities"; `harness/tickets/done/Dev-T3.md:11` limits the bootstrap-identity relaxation to the six listed full application viewports and says "For captures outside the six listed above, retain safe crops".

## Scope and contract

- For every `safe`-scope capture, compute the exact `regionBounds` written to the image and inspect all visible text inside that rectangle before capture. Do not limit inspection to crop-element descendants. Include text between, beside, or overlapping crop elements and visible teleported overlays whose rendered bounds intersect the image region; use the existing visibility rules.
- Inspect no text outside the written image region. A forbidden identity outside the image clip must not cause rejection.
- Captures outside `FULL_APPLICATION_CAPTURE_NAMES` must not show the configured bootstrap username or other excluded content. Where a widened inspection would now reject a capture, narrow the crop to the relevant real UI region or use a discontiguous region capture; never redact or rewrite page content.
- Keep the six Dev-T3 full-application exceptions, all other privacy checks, synthetic data rules, and failure handling unchanged. A capture that cannot be made safe fails explicitly.
- Out of scope: application behavior, `docs/user-guide/` hand edits, and `bugs-and-ideas.md`.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T23.md`
- `harness/tickets/done/Dev-T23.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- A node test with a synthetic DOM places a forbidden identity in the gap between crop elements and asserts the safe-capture preflight rejects it because the identity is inside the written bounding rectangle.
- A second synthetic case places the identity in a visible teleported overlay intersecting the written rectangle and asserts rejection.
- A control case places the same identity outside the written rectangle and passes; a hidden identity inside the rectangle is ignored according to the existing visibility rules.
- Existing tests for the six `FULL_APPLICATION_CAPTURE_NAMES` exceptions and the other capture scopes still pass unchanged.

Standard project checks (retain only those that apply):

- Frontend tooling changes: from `frontend/`, run `node --test tools/user-guide.node-test.mjs`, `npm run typecheck`, `npm test`, and `npm run build`.
- Guide generation: from the repository root, run `make user-guide` with no prestarted services and synthetic data only; do not stage or commit `docs/user-guide/`.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`.

## One-time manual verification

- Generate the guides and inspect every affected safe-scope image, including `admin-maintenance-record.png` and `admin-battery-record.png`; confirm that no non-exception image shows the configured bootstrap username or other excluded identity. Do not expose the identity in test output or reports.

## Acceptance criteria (the Evaluator judges)

- Safe-scope captures are rejected when excluded content appears anywhere in the exact written image region and are not rejected for content outside that region.
- `admin-maintenance-record.png` and every other non-exception capture no longer show the configured bootstrap username.
- Applicable checks pass, and behavior outside the declared scope is unchanged.

## Optional: Specification changes

None.
