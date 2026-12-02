# Dev-T22. Correct the VIEWER guide's battery example and battery-record alt text

Draft from Compliance-07-20261202-0338: refined for implementation

## Intent

The VIEWER guide describes the guide-created batteries differently from the browser journey and its screenshots. It says the batteries start at zero cycles and presents the seed date as the purchase date for the shared battery created by the guide journey. That journey gives Mara's pack seven earlier cycles and leaves the guide-created shared battery's lifetime count and purchase date unknown. The VIEWER battery-record alternative text also promises audit history that the image does not show.

Source: Compliance-07-20261202-0338, report `## Findings` entry 2, at revision `04875f6fd858c6dfa584488426089865958a9ff5`: `docs/user-guide-content/viewer.md:9` says "**Guide Shared Battery Feldner** (3 cells, 2000 mAh, 40C, purchased `2026-01-02`). The batteries start at zero cycles"; `docs/user-guide-content/pilot.md:9` and `docs/user-guide-content/admin.md:9` say "40C; the seed date is `2026-01-02`" and that the journey "enters seven earlier cycles for Mara's pack and leaves Eva's lifetime count and purchase date unknown"; `frontend/tools/browser-check.mjs:13476` runs `setValue(cdp, "#battery-cycles", 7)` for Mara's guide battery; `frontend/tools/browser-check.mjs:13247-13248` (`sharedRecord.cycles !== null ||`, `sharedRecord.purchaseDate !== null ||`) fail the journey unless the guide-created shared battery has a null lifetime count and purchase date; the generated `viewer-batteries-register-desktop.png` shows Guide Shared Battery Feldner with purchase date and lifetime cycles "Unknown", and `viewer-battery-record-desktop.png` shows Guide Battery Feldner with lifetime cycles 8; `docs/user-guide-content/viewer.md:35` alt text says "VIEWER battery workspace showing its permitted charge and audit history without management controls", but `frontend/tools/browser-check.mjs:1254-1262` crops `viewer-battery-record-desktop` to `[".detail-heading", ".detail-grid", ".charge-list"]`, and the generated image shows no audit history; `frontend/tools/user-guide.node-test.mjs:2977-2992` require each guide source to match `/Guide Shared Battery Feldner.*3 cells, 2000 mAh, 40C.*2026-01-02/u` and "recreates the same public examples as the bundled development seed through its own UI".

## Scope and contract

- Update `docs/user-guide-content/viewer.md` to distinguish the bundled development-seed example from the battery created by the guide's UI journey. Preserve the seed example's `2026-01-02` date so the existing seed-field assertions in `frontend/tools/user-guide.node-test.mjs` continue to pass. State that Mara's guide-created pack has seven earlier cycles and that the guide-created shared pack has an unknown lifetime count and purchase date; do not describe the journey-created pack as having the seed's purchase date.
- Change the `viewer-battery-record-desktop` alternative text to describe only the battery details and permitted charge history visible in its existing crop. Do not widen the capture or weaken safe-crop privacy checks.
- Add a durable guard so guide text cannot again say the guide-created batteries start at zero cycles or give the guide-created shared battery a known purchase date, while retaining the existing seed-field assertion for the bundled example.
- `docs/user-guide-content/viewer.md` is also in Dev-T14's fixed conversion set. Coordinate both tasks so the factual correction and any Simple English rewrite are preserved regardless of execution order; Dev-T14 must retain the seed-versus-journey distinction and accurate alternative text.
- Out of scope: the journey's battery values, application behavior, the specifications, `docs/user-guide/` hand edits, and `bugs-and-ideas.md`.
- Prerequisites: None; coordinate with Dev-T14 as stated above.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T22.md`
- `harness/tickets/done/Dev-T22.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `docs/user-guide-content/viewer.md`
- `frontend/tools/user-guide.node-test.mjs`
- `frontend/tools/browser-check.mjs` (only if the capture crop changes)

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- A named node test checks all three authored guide sources: each retains the bundled seed-date example, states that Mara's guide-created pack has seven earlier cycles and Eva's guide-created shared pack has unknown lifetime cycles and purchase date, and does not say the guide-created batteries start at zero cycles. The test verifies that the VIEWER battery-record alternative text describes the visible details/charge history and does not claim to show audit history.
- The existing `viewer-battery-record-desktop` crop and its privacy assertions remain unchanged; the existing safe-capture tests pass.

Standard project checks (retain only those that apply):

- Frontend tooling changes: from `frontend/`, run `node --test tools/user-guide.node-test.mjs`, `npm run typecheck`, `npm test`, and `npm run build`.
- Guide generation: from the repository root, run `make user-guide` with no prestarted services and synthetic data only; do not stage or commit `docs/user-guide/`.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`.

## One-time manual verification

- Generate the guides and confirm that the VIEWER battery text agrees with the VIEWER battery register and record images, and that the battery-record alt text describes only visible content.

## Acceptance criteria (the Evaluator judges)

- The bundled seed example remains accurately identified with its seed date, while the guide-created battery values match the executed journey.
- The `viewer-battery-record-desktop` alternative text describes only the details and charge history visible in the unchanged safe crop.
- Applicable checks pass, and behavior outside the declared scope is unchanged.

## Optional: Specification changes

None.
