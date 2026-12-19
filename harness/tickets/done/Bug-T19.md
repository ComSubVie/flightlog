# Bug-T19. Move battery pilot overrides into the preview table and style import inputs

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "docs/SPEC.md",
    "docs/user-guide-content/admin.md",
    "docs/user-guide-content/pilot.md",
    "frontend/SPEC.md",
    "frontend/src/features/dataTransfer/DataTransferView.test.ts",
    "frontend/src/features/dataTransfer/DataTransferView.vue",
    "frontend/tools/browser-check.mjs"
  ],
  "checks": [
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "typecheck"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "test"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "build"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "browser-check"]
    }
  ]
}
```

## Intent

On `/data-transfer`, the file inputs for flight import, battery import, and backup import look like plain text and are hard to recognize as controls. In the battery import flow, selecting a per-battery pilot override clears the preview result and hides the preview table. The override selectors also sit outside the table without a visible control surface, so they look like text until the user clicks them. Move the override selectors into the preview table's **Current pilots** column, keep the table visible when an override changes, and make the import file inputs visibly recognizable without changing backend behavior or import data.

## Scope and contract

- Limit visual and behavior changes to the `/data-transfer` view. Do not change backend code, API contracts, generated types, dependencies, `frontend/src/style.css`, shared components, or other views. Use scoped Data transfer styles and existing application colors and font families. Preserve role visibility, existing selectors and IDs unless stated, labels, request payloads, merge semantics, counts, warning text, and accessible names.
- Style all three file inputs in the Data transfer import flows: `#flight-import-file` (Flight history file), `#battery-import-file` (Battery data file), and `#backup-file` (Version-1 backup file). Each file input must show a visible control surface and a distinct file-selection button. Use the shared form-control presentation: at least 40px height, 12px text, white background `#fff`, visible 1px solid `#dce3dc` border, 4px radius, existing typography, padding, focus ring, and focus border. Style the file-selection button with a visible border or contrasting background from the existing application palette. Keep the selected filename visible, the native file picker behavior, disabled state, labels, IDs, and `accept` filters. Do not hide the native input or replace the browser file picker. Leave file inputs outside Data transfer, such as the model image field, unchanged.
- In the battery import preview result, remove the separate **Per-battery pilot overrides** section. Put each battery's override multi-select in the **Current pilots** cell of that battery's preview table row. Keep the existing **Battery** and **Action** columns and keep the visible current pilot names or `None` in the cell beside the selector. Keep the selector's existing `battery-override-<battery-key>` ID, option set, enabled, unambiguous, and writable rules, multi-select array binding, and override semantics: an empty selector uses the default pilots, and a selected override replaces the default pilots for that battery and is added to its existing associations. Give the selector a visible label such as `Override pilots` and an accessible name that identifies the battery and the override purpose. Style the multi-select as a visible form control with white background, visible 1px solid border, 4px radius, 12px text, padding, at least 40px height, and the existing focus ring. Preserve its multi-row list presentation and selection behavior so it does not look like plain text.
- Keep the existing explanatory text that an empty selector uses the default pilots and that selected pilots are added to existing associations. Update the table caption or labels only as needed to describe the in-table override controls. Keep the preview counts, battery names, actions, current pilot names, and table structure readable at desktop and narrow widths without page-level horizontal overflow.
- When a preview result is visible and the user changes a per-battery override, keep the preview result, counts, table, row, and override controls visible. Do not clear the preview or hide the table. Mark the preview as stale and show a visible `role="status"` message that states that the overrides changed and the preview must be refreshed before importing. Disable **Import merge** while the preview is stale. Keep **Preview merge** available to refresh the preview and keep **Cancel** available. Changing an override again keeps the stale state and keeps the table visible.
- While a preview result is visible, keep both **Preview merge** and **Import merge** actions available beside **Cancel** when not busy. **Preview merge** reruns the preview with the current default pilots and overrides. On success, replace the counts and table with the new preview, keep the current override selections, remove the stale status, enable **Import merge**, and keep keyboard focus on the **Preview merge** control. On refresh failure, keep the table and override selections visible, keep the stale status and disabled **Import merge**, and show the existing error alert. Protect the commit path so a stale preview cannot start an import request. Prevent duplicate requests and ignore stale responses as the flow does now.
- Keep the existing full preview clearing for file, format, default-pilot, identity, and route changes. A file change still clears the preview and override choices. Cancel still starts no request after prerequisite reads settle, closes the panel, and restores focus to **Import batteries**. Commit success and focus restoration to **Import batteries** remain unchanged.
- Keep existing loading, error, success, warning, disabled, and live-region behavior. Keep keyboard operation and visible focus states for the file inputs and override selectors.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T19.md`
- `harness/tickets/done/Bug-T19.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `docs/SPEC.md`
- `docs/user-guide-content/admin.md`
- `docs/user-guide-content/pilot.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`

The frontend source and test paths are covered by the built-in `frontend/src/` allowance. Each listed additional path is a supported exact declaration in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `data-transfer-import-file-controls-browser`: extend the real-browser check in `frontend/tools/browser-check.mjs` to open the Flight import, Battery import, and backup import states and assert that `#flight-import-file`, `#battery-import-file`, and `#backup-file` are rendered, enabled, visible, and labelled. At the 1280x900 desktop viewport, assert each file input has at least 40px rendered height, a visible solid border, a non-transparent background, a positive border radius, and 12px text, and assert its file-selection button has a visible border or contrasting background. Assert that selecting a synthetic file through `setBrowserFile` still updates the visible selected filename and lets the existing preview flows proceed. Add a hidden-control negative regression that applies `visibility: hidden` to a synthetic probe control or clone and proves the visibility assertion rejects it. Keep the existing file input IDs, accept filters, disabled behavior, and preview requests working.
- `battery-import-overrides-component`: update `frontend/src/features/dataTransfer/DataTransferView.test.ts`. Assert that after preview each battery row in `.preview-table tbody` contains `#battery-override-<battery-key>` inside its **Current pilots** cell, the cell still shows the current pilot names or `None`, each selector has an accessible name that identifies the battery and override purpose, and no separate `.battery-import-overrides` section exists. Assert that the override selectors bind to arrays without Vue warnings. Assert that changing an override keeps `.battery-import .preview-result`, the table row, the selector, and the override value visible; sets a visible stale `role="status"` message; disables **Import merge**; keeps **Preview merge** enabled; and does not call the import API. Assert that **Preview merge** calls the preview API with the current defaults and overrides, keeps the table visible while pending, removes the stale status on success, and enables **Import merge**. Assert that a refresh failure keeps the table and overrides, keeps the stale state and disabled **Import merge**, and shows the error alert. Assert that clicking or invoking **Import merge** while stale starts no import request. Keep and adapt the existing file, format, default-pilot, identity, and route invalidation tests so those changes still clear the preview, with a file change also clearing overrides. Keep the existing commit, focus, duplicate-request, stale-response, error-retention, and Cancel tests passing.
- `battery-import-preview-overrides-browser`: update `openBatteryImportForPreview` and the battery import browser scenarios in `frontend/tools/browser-check.mjs`. Assert that the override selector for the synthetic battery is inside the row whose first cell is the battery name and inside the **Current pilots** cell, that the cell shows the existing pilot name or `None`, and that the computed selector style has a visible border, non-transparent background, positive radius, and at least 40px rendered height. Select a different override and assert that the preview result and table remain visible, the stale status is visible, **Import merge** is disabled, and **Preview merge** is enabled. Refresh the preview, wait for a new `/api/battery-transfers/preview` request, assert the table remains and **Import merge** becomes enabled, then commit and keep the existing authoritative count and focus assertions. In the PILOT idempotent preview, assert the existing pilot name and the override selector are in the same **Current pilots** cell.
- `battery-import-documentation-review`: review `frontend/SPEC.md`, `docs/SPEC.md`, `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `README.md` against the implementation. Update stale statements that say an override change clears the preview and document that overrides are in the preview table's **Current pilots** column, that override changes keep the table visible and mark the preview stale, and that file, format, default-pilot, identity, and route changes still clear the preview. Keep the existing **Per-battery pilot overrides** wording where the user guides or their tests require it. Verify that the backend preview-token binding and `409` stale contract remain unchanged. Record the review evidence in the handoff.
- `data-transfer-existing-behavior-regressions`: keep all existing `frontend/src/features/dataTransfer/DataTransferView.test.ts` tests and configured browser scenarios passing, including flight and backup import, export, layout presentation, select presentation, role visibility, focus, Cancel, stale-response, duplicate-request, and user-guide tests. Preserve existing control IDs and accessible names needed by those checks.
- Retain these exact screenshot files under the active run folder's `evidence/` directory (replace `<run-id>` with that folder's actual ID) and cite each literal full path in the handoff; screenshots remain run evidence, not implementation-commit paths:
  - `harness/runs/<run-id>/evidence/data-transfer-admin-flight-import-file-1280x900.png` — ADMIN `/data-transfer` at 1280x900 with the Flight import panel open and the styled flight history file input visible.
  - `harness/runs/<run-id>/evidence/data-transfer-admin-battery-import-file-1280x900.png` — ADMIN `/data-transfer` at 1280x900 with the Battery import panel open and the styled battery data file input visible.
  - `harness/runs/<run-id>/evidence/data-transfer-admin-battery-import-preview-1280x900.png` — ADMIN `/data-transfer` at 1280x900 with a synthetic battery import preview table showing the **Current pilots** cell with the visible per-row override selector.
  - `harness/runs/<run-id>/evidence/data-transfer-admin-battery-override-stale-1280x900.png` — ADMIN `/data-transfer` at 1280x900 after selecting a battery override, showing that the preview table remains visible, the stale status is shown, **Import merge** is disabled, and **Preview merge** is available.
  - `harness/runs/<run-id>/evidence/data-transfer-admin-backup-import-file-1280x900.png` — ADMIN `/data-transfer` at 1280x900 with the styled version-1 backup file input visible.
  - `harness/runs/<run-id>/evidence/data-transfer-pilot-battery-preview-390x844.png` — PILOT `/data-transfer` at 390x844 with a battery preview table showing the override selector inside the **Current pilots** cell, readable without page-level horizontal overflow.

Standard project checks:

- From `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The configured browser check uses the documented local environment (root `.env`, installed dependencies, and Chrome) and runs `node tools/browser-check.mjs`; it does not install packages. `make browser-check-container` builds an image and runs `npm ci`; do not use it unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- No backend, API annotation, OpenAPI generation, or frontend API type generation is required because no API contract changes.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="docs/SPEC.md docs/user-guide-content/admin.md docs/user-guide-content/pilot.md frontend/SPEC.md"` from the repository root, then run `git diff --check`.
- Audit the final changed-path list. Only the declared implementation paths may change. Confirm no backend, API contract, generated type, dependency, shared stylesheet, other view, data, permission, or unrelated file changed.

## One-time manual verification

- Inspect the six retained screenshots at the viewports and states listed above. Confirm that all three file inputs have a visible control surface and a distinct selection button, that the override multi-select is visibly styled inside the **Current pilots** cell, that the preview table remains visible with a stale notice and disabled **Import merge** after an override change, and that the narrow view has no page-level horizontal overflow. Record any visual mismatch with the screenshot path and the failing element.

## Acceptance criteria

- The flight, battery, and backup file inputs on `/data-transfer` show a visible form-control surface and a distinct file-selection button while keeping their IDs, labels, selected filename, disabled state, accept filters, and native file picker behavior. Other views' file inputs stay unchanged. `data-transfer-import-file-controls-browser`, the retained screenshots, and the existing file import scenarios verify this.
- The battery import preview table contains each battery's visible override multi-select inside its **Current pilots** cell beside the current pilot names or `None`. The separate **Per-battery pilot overrides** section is gone, and the selector keeps its ID, options, array binding, override semantics, and accessible name. `battery-import-overrides-component` and `battery-import-preview-overrides-browser` verify this.
- Changing a battery override keeps the preview result and table visible, shows a stale status, disables **Import merge**, and keeps **Preview merge** available. Refreshing the preview updates the table, keeps the override selections, removes the stale status, and re-enables **Import merge**. Refresh failures keep the table, overrides, and stale state. Stale previews cannot start an import request. `battery-import-overrides-component` and `battery-import-preview-overrides-browser` verify this.
- File, format, default-pilot, identity, and route changes still clear the preview as before, and Cancel, commit focus restoration, duplicate-request protection, stale-response handling, and role visibility remain unchanged. `battery-import-overrides-component`, `battery-import-preview-overrides-browser`, and `data-transfer-existing-behavior-regressions` verify this.
- The documentation and specifications describe the in-table override controls, visible import inputs, and stale preview behavior consistently. `battery-import-documentation-review` verifies this.
- The six named screenshot files exist under the active run folder's `evidence/` directory and are cited in the handoff. Frontend typecheck, tests, production build, and the configured browser check pass, and only declared paths change.

## Optional: Specification changes

- `docs/SPEC.md` and `frontend/SPEC.md` may change only for the `/data-transfer` UI behavior described above: the styled file inputs, the in-table per-battery override selectors, the retained stale preview table, and the preserved backend preview-token and `409` contract. Keep `docs/user-guide-content/admin.md` and `docs/user-guide-content/pilot.md` consistent with these statements and verify that no contradiction remains.
