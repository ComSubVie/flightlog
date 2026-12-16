# Bug-T18. Align the Data transfer page with the application visual style

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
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

On the `/data-transfer` page, flight export/import and the administrator-only global backup workflow sit in one flat stack with no visible separation. The **Download JSON backup**, **Preview merge**, **Import merge**, **Confirm replacement**, **Cancel**, and **Retry download** controls use only a primary or secondary modifier without the shared button base class, so they look different from other buttons in the application. The JSON backup preview tables have no table presentation, and the successful merge result is one long sentence of collection counts. The page does not match the rest of the application, including the stacked section presentation of Users & access. Align the page with the application's existing visual language without changing its behavior.

## Scope and contract

- This ticket repairs the visual presentation of `/data-transfer` only. Preserve all existing transfer, preview, import, backup download, replace, role visibility, permission, validation, stale-response, focus, disabled, and request behavior. Do not change backend code, API contracts, generated types, request payloads, counts, accessible names, control IDs, option labels, or warning text.
- Organize the page into two distinct, clearly labeled parts using the same stacked section pattern as the Users & access view (its `section-band` headings and section spacing): a `Flight transfers` part that contains flight export and flight import, and an administrator-only `Global backup` part that contains the sensitive-backup warning/download and the JSON backup preview/import workflow. Keep the page heading `Data transfer` and its existing dynamic description. Use stacked sections, not tabs or collapsible panels, to match the existing administration views. The two parts must have visible vertical separation and must not read as one continuous stack.
- Keep the existing role visibility: ADMIN sees the flight-transfer part and the global-backup part; PILOT sees the flight-transfer part only; VIEWER sees flight export only. The existing `.flight-export-controls`, `.flight-import`, `.backup-warning`, `.backup-import`, and `.preview-result` containers and existing element IDs (`#flight-export-format`, `#flight-import-mode`, `#flight-import-format`, `#flight-import-file`, `#backup-file`, `#backup-mode`) must remain available for existing tests and browser checks. Keep the accessible names of the controls and the existing status and alert roles.
- Apply the shared application button presentation to every action button in the view, including **Export flights**, **Import flights**, **Preview merge**, **Import merge**, **Confirm replacement**, **Cancel**, **Download JSON backup**, and **Retry download**. Use the shared `.button` base class with the existing primary or secondary variant instead of a variant-only class. Each button must match the computed height, font, colors, border, radius, padding, disabled state, focus ring, and hover treatment of the application's shared primary and secondary buttons on other views. Keep the current primary and secondary meaning and the disabled and busy behavior.
- Style the JSON backup preview tables (`Validated merge preview` and `Validated replace preview`) with the shared table presentation used by Users & access and the resource registers: the shared `table-shell` container, horizontal scroll wrapper, and `data-table` table styling, including header row, row separators, cell padding, typography, and hover. Keep the existing `tbody tr` structure, collection row headers, `caption`, column headers, and exact counts. Ensure the table remains readable and does not create page-level horizontal overflow at desktop or narrow viewports.
- Present the successful global backup completion result as a structured, styled success summary instead of one long sentence. Keep a `role="status"` container with `tabindex="-1"` that contains a clear `Merge completed` or `Replacement completed` heading and a structured table or list of the authoritative per-collection counts with one row or item per collection and explicit create, update, and unchanged labels and values. Preserve the exact server counts, the focus move to this summary, `aria-live="polite"`, and the Replace reauthentication flow. Do not display all counts as one semicolon-separated string.
- Style the flight import preview, backup download status, loading, error, retry, and success states with the same application panel, typography, spacing, and state presentation. Keep their existing text, roles, live regions, and behavior. Keep the existing warning notes and destructive confirmation presentation clear and distinguishable.
- Keep all new CSS scoped to the Data transfer view or use the existing shared application classes without changing their definitions. Do not change `frontend/src/style.css`, shared stylesheet rules, shared components, or any other view's presentation. Use the existing application color tokens, fonts, radii, borders, and spacing; do not add dependencies or new design libraries.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T18.md`
- `harness/tickets/done/Bug-T18.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `frontend/tools/browser-check.mjs`

The frontend source and test paths are covered by the built-in `frontend/src/` allowance. The listed additional path is a supported exact declaration in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `data-transfer-presentation-component`: update `frontend/src/features/dataTransfer/DataTransferView.test.ts` to assert that the page renders distinct `Flight transfers` and `Global backup` section headings with the existing containers and accessible names; that every action button in the view has the shared `button` base class plus the correct primary or secondary variant; that both JSON backup preview tables use the shared `table-shell` and `data-table` presentation while keeping their existing captions, column headers, row structure, and counts; and that a successful Merge or Replace renders a structured completion summary with one entry per collection, the exact create/update/unchanged counts, the `Merge completed` or `Replacement completed` heading, `role="status"`, `tabindex="-1"`, and focus on that summary. Replace the old assertion that expects one concatenated `charges: 0 created, 0 updated, 0 unchanged` summary string with assertions for the structured per-collection entries while keeping the focus, counts, and reauthentication checks.
- `data-transfer-visual-consistency-browser`: add or extend a real-browser scenario in `frontend/tools/browser-check.mjs` at a 1280x900 desktop viewport as ADMIN. Compare the computed presentation of every Data transfer action button with the shared primary and secondary button baseline on an unmodified view such as Users & access at the same browser, viewport, zoom, loaded font assets, and focus state; assert matching height and min-height, font family, size and weight, text color, background color, border widths/styles/colors, border radius, padding, and focus ring. Assert that the `Flight transfers` and `Global backup` parts have visible headings, do not overlap, and have a clear vertical gap of at least 20px. In the synthetic version-1 Merge preview and Replace preview, assert that the preview table uses the shared `table-shell` and `data-table` computed header, row border, padding, and typography presentation matching the `.data-table` baseline on Users & access at the same viewport, while the existing exact-count row assertions still pass. After the synthetic Merge, assert that the `role="status"` completion summary has the visible `Merge completed` heading, a structured table or list with one entry per collection, the exact create/update/unchanged counts, and focus.
- `data-transfer-narrow-layout-browser`: repeat the `/data-transfer` layout check at a 390x844 viewport for ADMIN and PILOT. Assert that the sections stack in the viewport, that no action button overflows the viewport or loses the shared height and font size, that the preview table scrolls inside its container without page-level horizontal overflow, and that PILOT still sees no global-backup part.
- `data-transfer-existing-behavior-regressions`: keep all existing `frontend/src/features/dataTransfer/DataTransferView.test.ts` behavior tests and the configured browser scenarios passing. Preserve the existing selectors, accessible names, roles, labels, warning copy, and text needed by the export, import, backup download, preview, Cancel focus restoration, stale-response, role visibility, and user-guide capture flows, including `admin-data-transfer-desktop`, `admin-flight-import-desktop`, `admin-json-merge-preview`, `admin-json-replace-preview`, `pilot-flight-import-desktop`, and the viewer and pilot flight-export captures.
- Retain these exact screenshot files under the active run folder's `evidence/` directory (replace `<run-id>` with that folder's actual ID) and cite each literal full path in the handoff; screenshots remain run evidence, not implementation-commit paths:
  - `harness/runs/<run-id>/evidence/data-transfer-admin-desktop-1280x900.png` — ADMIN `/data-transfer` at 1280x900 after load, showing the separated Flight transfers and Global backup parts and consistent shared buttons.
  - `harness/runs/<run-id>/evidence/data-transfer-admin-merge-preview-1280x900.png` — ADMIN `/data-transfer` at 1280x900 with a synthetic version-1 Merge preview showing the styled preview table.
  - `harness/runs/<run-id>/evidence/data-transfer-admin-merge-success-1280x900.png` — ADMIN `/data-transfer` at 1280x900 after a successful Merge showing the structured completion summary.
  - `harness/runs/<run-id>/evidence/data-transfer-pilot-mobile-390x844.png` — PILOT `/data-transfer` at 390x844 showing the flight-transfer section and no global-backup part or horizontal overflow.

Standard project checks:

- From `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The configured browser check uses the documented local environment (root `.env`, installed dependencies, and Chrome) and runs `node tools/browser-check.mjs`; it does not install packages. The `make browser-check-container` target builds an image and runs `npm ci`; do not use it unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- No backend, API annotation, OpenAPI generation, or frontend API type generation is required because no API contract changes.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`.
- Audit the final changed-path list. Only the declared implementation paths may change. Confirm no backend, API contract, generated type, dependency, shared stylesheet, other view, data, permission, or unrelated file changed.

## One-time manual verification

- Inspect the four retained screenshots at the viewports and states listed above. Confirm that the flight-transfer and global-backup parts have visible separation and headings, the action buttons match the shared primary and secondary button appearance, the preview table has the shared table presentation, the completion summary is structured and readable, and the PILOT narrow view excludes the global-backup part with no horizontal overflow. Record any visual mismatch with the screenshot path and the failing element.

## Acceptance criteria

- The `/data-transfer` page presents `Flight transfers` and `Global backup` as distinct, clearly labeled stacked sections matching the Users & access section presentation, with visible vertical separation and unchanged role visibility. `data-transfer-presentation-component` and `data-transfer-visual-consistency-browser` verify this.
- Every Data transfer action button uses the shared application button presentation while keeping its accessible name, primary or secondary meaning, disabled and busy behavior, and focus ring. `data-transfer-presentation-component` and `data-transfer-visual-consistency-browser` verify this.
- The JSON backup Merge and Replace preview tables use the shared table presentation, keep their captions, headers, rows, and exact counts, and produce no page-level horizontal overflow at desktop or narrow viewports. `data-transfer-presentation-component`, `data-transfer-visual-consistency-browser`, and `data-transfer-narrow-layout-browser` verify this.
- A successful global backup Merge or Replace shows a structured, styled completion summary with one entry per collection and the authoritative create/update/unchanged counts, while keeping the `role="status"` focus, live region, and reauthentication behavior. `data-transfer-presentation-component` and `data-transfer-visual-consistency-browser` verify this.
- Flight import preview and all data-transfer loading, error, retry, success, and warning states match the application look and feel. Existing behavior, selectors, text, tests, and browser scenarios remain unchanged or updated only for the structured summary assertions. No shared stylesheet rule or other view changes.
- The four named screenshot files exist under the active run folder's `evidence/` directory and are cited in the handoff. Frontend typecheck, tests, production build, and the configured browser check pass, and only declared paths change.

## Optional: Specification changes

None.
