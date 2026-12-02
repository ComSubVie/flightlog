# Dev-T25. Frame guide captures so their described content is visible and readable

Draft from Compliance-07-20261202-0338: refined for implementation

## Intent

Some generated guide screenshots cut off or shrink the content that their guide text and alternative text describe. The ADMIN flight-creation image cuts off the event field and save control, and its highlight extends past the scrolled dialog over the dimmed page. The ADMIN model form does not visibly show its selected pilot in the inspected image, despite the journey asserting that selection. The PILOT maintenance image is too small to read comfortably and its highlight crosses the text. The VIEWER comment image captures only the note, not the full comment row. Readers cannot see or read the content the guide asks them to compare.

Source: Compliance-07-20261202-0338, report `## Findings` entry 5, at revision `04875f6fd858c6dfa584488426089865958a9ff5`: `frontend/tools/browser-check.mjs:836-842` capture `admin-flight-create-form` with `target: "form.modal-body"` and `scope: "workspace"`; the generated `admin-flight-create-form.png` (1032x1313) cuts off the "Incident / event" input at the bottom edge of the scrollable dialog, does not show the save control, and draws the dashed highlight below the dialog over the dimmed register, while `docs/user-guide-content/admin.md:83` alt text says "synthetic pilot, model, airfield, count, and event visible before saving"; `frontend/tools/browser-check.mjs:779-786` capture `admin-model-create-form` with the same target and `viewportClip: true`, and the generated image also draws the highlight below the dialog over the dimmed page; `frontend/tools/browser-check.mjs:1129-1143` capture `pilot-maintenance-record-desktop` as four discontiguous `safe` regions, and in the generated image (960x246) the note "Synthetic maintenance note Feldner" and comment "Synthetic PILOT guide comment" are small, low-contrast text with the dashed highlight borders over the first letters; `frontend/tools/browser-check.mjs:1236-1243` capture `viewer-comment-record` as a `row` region of `.activity-copy span`, and the generated image is 235x25 pixels showing only "Synthetic VIEWER guide comment" without its author or time, while `docs/user-guide-content/viewer.md:55` alt text calls it a "VIEWER model comment row"; `harness/checks/Compliance-07.md:18` requires that "relevant controls and outcomes are visible, readable, and not obscured by loading states, dialogs, or clipping".

## Scope and contract

- Reframe all four captures named in the `Source:` line without changing application layout or styles:
  - `admin-flight-create-form` must show the selected pilot, model, airfield, count, event field, and enabled Save flight control. If the form scrolls, reuse the existing `captureScrollablePanel` pattern so top and bottom fields appear uncropped in the composed image; each must be visible within the dialog when its segment is captured. Keep the highlight inside the visible dialog; do not draw it over the dimmed page.
  - `admin-model-create-form` must show the selected synthetic pilot by its human-readable name and every other field promised by its guide text or alternative text. Capture only after the selected value is rendered. Keep the highlight inside the visible dialog.
  - `pilot-maintenance-record-desktop` must show the synthetic maintenance date and note and the saved comment at a readable scale. Use regions large enough to keep highlight borders outside the text; preserve the discontiguous safe-capture boundary.
  - `viewer-comment-record` must show the complete synthetic comment row, including its text, author, and timestamp, rather than only `.activity-copy span`. Update its alternative text to describe those visible parts.
- Before capturing either form, wait for the relevant requests to complete and assert that every asynchronous select is enabled and contains exactly one option matching the expected human-readable identity and selection context. Assert the selected displayed name, not only an internal ID. Do not capture while options are pending, select by an internal ID to bypass a missing option, or add arbitrary delays. If an option is missing or ambiguous, diagnose the actual response and prerequisite records.
- Keep highlights outside the text they mark and within the actual visible dialog or row bounds. Add deterministic geometry assertions for all named content and highlights; keep the human readability review below because pixel geometry alone cannot establish that small text is legible.
- Keep the privacy scope rules (`safe` crops stay safe; do not widen into account chrome or excluded content), synthetic data, and failure handling unchanged. Coordinate crop changes with Dev-T23 so whole-written-region privacy inspection remains in force.
- `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md` are also in Dev-T14's fixed conversion set. Coordinate both tasks so the capture descriptions and any Simple English rewrite are preserved regardless of execution order; Dev-T14 must retain their accurate meaning.
- Out of scope: application layout or styling changes, `docs/user-guide/` hand edits, and `bugs-and-ideas.md`.
- Prerequisites: None; coordinate capture-tool changes with Dev-T23 and documentation wording with Dev-T14 as stated above.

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
- `docs/user-guide-content/viewer.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Before `admin-flight-create-form` is written, the browser journey asserts that the selected pilot, model, airfield, count, event input, and enabled Save flight control are rendered and lie inside the image clip. For a composed scrollable-panel capture, assert that each control is visible and unclipped in the captured segment containing it rather than requiring top and bottom controls to share one scroll position.
- Before `admin-model-create-form` is written, the browser journey asserts that the exact expected pilot option is selected and its human-readable name is visible in the rendered form. Reconcile the generated screenshot with this state; do not weaken the selected-value assertion if a stale or misframed image appears blank.
- For both ADMIN form captures, a node test asserts that the highlight rectangle is contained within the visible dialog bounds and that the required control text bounds lie inside the image clip.
- The PILOT maintenance pre-capture assertion checks that the maintenance date, synthetic note, and saved comment are present in the selected safe regions; its highlight bounds do not intersect those text bounds.
- The VIEWER comment pre-capture assertion verifies that the complete activity row, including the synthetic comment, author, and timestamp, lies within the capture bounds. A node test checks the inventory and alternative text against this full-row capture.
- Existing node tests `selector consumer waits for enabled options and never dispatches on missing or ambiguous matches`, `dependent selector diagnostics retain pilot prerequisite and match counts`, and `guide model selection failures retain the actual pilot response through the guide consumer` cover disabled/not-yet-ready controls, missing matches, duplicate matches, and response diagnostics. Keep those cases passing; selector failures must retain the actual response context and must not dispatch a selection.
- Human review is required for readability at 100% image scale because DOM geometry does not establish visual legibility. The generated images are not replaced by a minimum-pixel threshold.

Standard project checks (retain only those that apply):

- Frontend tooling changes: from `frontend/`, run `node --test tools/user-guide.node-test.mjs`, `npm run typecheck`, `npm test`, and `npm run build`.
- Guide generation: from the repository root, run `make user-guide` with no prestarted services and synthetic data only; do not stage or commit `docs/user-guide/`.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`.

## One-time manual verification

- Generate the guides with `make user-guide`. At 100% image scale, inspect `admin-flight-create-form.png`, `admin-model-create-form.png`, `pilot-maintenance-record-desktop.png`, and `viewer-comment-record.png`. Confirm every named field or record detail is readable without zoom, each highlight stays inside the intended visible region and does not cross text, the model form shows the selected pilot, and the VIEWER image shows the author and timestamp with the comment.

## Acceptance criteria (the Evaluator judges)

- Each named capture shows the controls and outcomes its guide and alternative text describe, with required content inside the written clip and readable at 100% image scale.
- Both ADMIN form captures show their selected values and all required controls inside the visible dialog; their highlights do not extend over the dimmed page.
- The PILOT maintenance capture keeps its existing safe/discontiguous boundary while making the maintenance date, note, and comment readable; the VIEWER capture shows the complete comment row and has matching alternative text.
- Privacy checks and all journeys still pass, and behavior outside the declared scope is unchanged.

## Optional: Specification changes

None.
