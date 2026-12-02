# Dev-T25. Frame guide captures so their described content is visible and readable

Draft from Compliance-07-20261202-0338: needs Ticket Author refinement before implementation

## Intent

Some generated guide screenshots cut off or shrink the content that their guide text and alternative text describe. The ADMIN flight-creation image cuts off the event field that its alternative text says is visible, and its highlight extends past the scrolled dialog over the dimmed page. Other images are very small or have highlight borders over the text. Readers cannot see the outcome or control that the guide asks them to compare.

Source: Compliance-07-20261202-0338, report `## Findings` entry 5, at revision `04875f6fd858c6dfa584488426089865958a9ff5`: `frontend/tools/browser-check.mjs:836-842` capture `admin-flight-create-form` with `target: "form.modal-body"` and `scope: "workspace"`; the generated `admin-flight-create-form.png` (1032x1313) cuts off the "Incident / event" input at the bottom edge of the scrollable dialog, does not show the save control, and draws the dashed highlight below the dialog over the dimmed register, while `docs/user-guide-content/admin.md:83` alt text says "synthetic pilot, model, airfield, count, and event visible before saving"; `frontend/tools/browser-check.mjs:779-786` capture `admin-model-create-form` with the same target and `viewportClip: true`, and the generated image also draws the highlight below the dialog over the dimmed page; `frontend/tools/browser-check.mjs:1129-1143` capture `pilot-maintenance-record-desktop` as four discontiguous `safe` regions, and in the generated image (960x246) the note "Synthetic maintenance note Feldner" and comment "Synthetic PILOT guide comment" are small, low-contrast text with the dashed highlight borders over the first letters; `frontend/tools/browser-check.mjs:1236-1243` capture `viewer-comment-record` as a `row` region of `.activity-copy span`, and the generated image is 235x25 pixels showing only "Synthetic VIEWER guide comment" without its author or time, while `docs/user-guide-content/viewer.md:55` alt text calls it a "VIEWER model comment row"; `harness/checks/Compliance-07.md:18` requires that "relevant controls and outcomes are visible, readable, and not obscured by loading states, dialogs, or clipping".

## Scope and contract

- For the four captures named in the `Source:` line, frame the capture so the content named by its guide text and alternative text is fully visible and readable, and the highlight stays inside the visible region it marks. For dialogs with internal scrolling, either scroll the relevant fields into view or capture the visible dialog and describe only what is visible. The Ticket Author decides the per-capture approach.
- The `admin-flight-create-form` case is objective (alt text promises the event field). The other three cases are manual presentation judgments from this audit; the Ticket Author confirms the target readability before implementation.
- Update the alternative text where a capture still cannot show the promised content. Keep the privacy scope rules (`safe` crops stay safe; do not widen into account chrome or excluded content), synthetic data, and failure handling unchanged.
- Out of scope: application layout or styling changes, `docs/user-guide/` hand edits, and `bugs-and-ideas.md`.
- Prerequisites: None. Coordinate with `Dev-T23` if both change safe-scope capture code.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T25.md`
- `harness/tickets/done/Dev-T25.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`
- `docs/user-guide-content/admin.md`
- `docs/user-guide-content/pilot.md`
- `docs/user-guide-content/viewer.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Before writing `admin-flight-create-form`, the journey asserts that the event input and the other fields named in its alternative text are inside both the capture clip and the dialog's visible scroll area.
- A node test asserts that a dialog-form capture's highlight rectangle is clamped to the visible bounds of its scroll container.
- For each reframed capture, a test or pre-capture assertion checks the minimum image size or included context the Ticket Author specifies.

Standard project checks (retain only those that apply):

- Frontend tooling changes: from `frontend/`, run `node --test tools/user-guide.node-test.mjs`.
- Guide generation: from the repository root, run `make user-guide` with no prestarted services and synthetic data only; do not stage or commit `docs/user-guide/`.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`.

## One-time manual verification

- Generate the guides and confirm by inspection that each of the four images shows its described content readably, with the highlight inside the marked visible region.

## Acceptance criteria (the Evaluator judges)

- Each named capture shows the controls and outcomes its guide and alternative text describe, readably and without clipping.
- Privacy checks and all journeys still pass, and behavior outside the declared scope is unchanged.

## Optional: Specification changes

None.
