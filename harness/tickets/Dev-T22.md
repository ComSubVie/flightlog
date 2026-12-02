# Dev-T22. Correct the VIEWER guide's battery example and battery-record alt text

Draft from Compliance-07-20261202-0338: needs Ticket Author refinement before implementation

## Intent

The VIEWER guide describes the starting state of the guide batteries differently from the browser journey that creates them and from the VIEWER screenshots in the same guide. It says Eva's shared battery was purchased on `2026-01-02` and that both batteries start at zero cycles. The journey leaves Eva's purchase date and lifetime count unknown and enters seven earlier cycles for Mara's pack. The ADMIN and PILOT guides already describe this correctly. The alternative text of the VIEWER battery-record image also promises an audit history that the image does not show. VIEWER readers get wrong expected outcomes and a wrong image description.

Source: Compliance-07-20261202-0338, report `## Findings` entry 2, at revision `04875f6fd858c6dfa584488426089865958a9ff5`: `docs/user-guide-content/viewer.md:9` says "**Guide Shared Battery Feldner** (3 cells, 2000 mAh, 40C, purchased `2026-01-02`). The batteries start at zero cycles"; `docs/user-guide-content/pilot.md:9` and `docs/user-guide-content/admin.md:9` say "40C; the seed date is `2026-01-02`" and that the journey "enters seven earlier cycles for Mara's pack and leaves Eva's lifetime count and purchase date unknown"; `frontend/tools/browser-check.mjs:13476` runs `setValue(cdp, "#battery-cycles", 7)` for Mara's guide battery; `frontend/tools/browser-check.mjs:13247-13248` (`sharedRecord.cycles !== null ||`, `sharedRecord.purchaseDate !== null ||`) fail the journey unless the guide-created shared battery has a null lifetime count and purchase date; the generated `viewer-batteries-register-desktop.png` shows Guide Shared Battery Feldner with purchase date and lifetime cycles "Unknown", and `viewer-battery-record-desktop.png` shows Guide Battery Feldner with lifetime cycles 8; `docs/user-guide-content/viewer.md:35` alt text says "VIEWER battery workspace showing its permitted charge and audit history without management controls", but `frontend/tools/browser-check.mjs:1254-1262` crops `viewer-battery-record-desktop` to `[".detail-heading", ".detail-grid", ".charge-list"]`, and the generated image shows no audit history; `frontend/tools/user-guide.node-test.mjs:2977-2992` require each guide source to match `/Guide Shared Battery Feldner.*3 cells, 2000 mAh, 40C.*2026-01-02/u` and "recreates the same public examples as the bundled development seed through its own UI".

## Scope and contract

- Correct `docs/user-guide-content/viewer.md:9` so the battery starting state matches the executed journey: Mara's pack has seven earlier cycles, and Eva's shared pack has an unknown lifetime count and purchase date. The text must keep matching the seed-field assertions in `frontend/tools/user-guide.node-test.mjs:2977-2992`; the ADMIN and PILOT wording ("the seed date is `2026-01-02`") is one compliant form.
- Correct the `viewer-battery-record-desktop` alternative text at `docs/user-guide-content/viewer.md:35` so it describes only what the capture shows, or widen the capture to include the audit history if that is safe under the existing safe-crop privacy rules. The Ticket Author chooses; do not weaken privacy checks.
- Add a durable guard so a guide source cannot again claim zero starting cycles or a known shared-battery purchase date that the journey does not create.
- `docs/user-guide-content/viewer.md` is also in the conversion set of open `Dev-T14` (Simple English rewrite, facts unchanged). Coordinate the order of the two tickets.
- Out of scope: the journey's battery values, application behavior, the specifications, `docs/user-guide/` hand edits, and `bugs-and-ideas.md`.
- Prerequisites: None.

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

- A node test asserts that no role guide source states that the guide batteries start at zero cycles or gives Guide Shared Battery Feldner a known purchase date, while the existing seed-field assertions still pass.
- If the capture crop changes, the existing safe-capture privacy tests still pass for `viewer-battery-record-desktop`.

Standard project checks (retain only those that apply):

- Frontend tooling changes: from `frontend/`, run `node --test tools/user-guide.node-test.mjs`.
- Guide generation: from the repository root, run `make user-guide` with no prestarted services and synthetic data only; do not stage or commit `docs/user-guide/`.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`.

## One-time manual verification

- Generate the guides and confirm that the VIEWER battery text agrees with the VIEWER battery register and record images, and that the battery-record alt text describes only visible content.

## Acceptance criteria (the Evaluator judges)

- The VIEWER guide's battery example agrees with the executed journey and with the ADMIN and PILOT guides.
- The `viewer-battery-record-desktop` alternative text matches the image content.
- Applicable checks pass, and behavior outside the declared scope is unchanged.

## Optional: Specification changes

None.
