# Feature-T27. Open airfield edits in a modal dialog

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "docs/user-guide-content/admin.md",
    "frontend/SPEC.md",
    "frontend/src/features/resources/ResourceDetailView.vue",
    "frontend/src/features/resources/ResourceEditor.vue",
    "frontend/src/features/resources/airfieldAeroclub.test.ts",
    "frontend/src/features/resources/airfieldCoordinates.test.ts",
    "frontend/src/features/resources/airfieldShares.test.ts",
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

When an eligible user selects the airfield **Edit details** icon, the edit form opens below the map in the detail page. The owner wants the same modal presentation as the Add airfield form. Opening the airfield editor in a modal keeps the detail page and map in place behind the dialog and removes the long inline form from the page flow.

## Scope and contract

- This ticket changes only the airfield edit flow on `/airfields/:id` and the airfield edit-form capture and checks. Do not change the airfield detail summary, badges, coordinates, website icon, Aeroclub info control, map, shares panel, history, API, backend, authorization, validation, or stored data. Do not change pilot, model, battery, or flight detail views in this ticket.
- The airfield **Edit details** icon remains a small header icon with accessible name `Edit details` and tooltip `Edit details`. It stays hidden while the edit dialog is open. A caller without edit permission still sees no edit icon.
- Selecting the edit icon opens a modal dialog instead of rendering the edit form below the map. The dialog uses the shared modal presentation from the Add airfield form in `frontend/src/features/resources/ResourceEditor.vue`: `modal-backdrop`, `modal-panel`, `modal-header`, `modal-body`, and `modal-close`. The modal has `role="dialog"`, `aria-modal="true"`, and an accessible title `Edit airfield` linked with `aria-labelledby`. It includes a close button with accessible name `Close form`, a **Cancel** button, and the existing **Save changes** button.
- The modal overlay must cover the full viewport and must not be clipped or displaced by the page-entry animation, page layout, or scrolling content. It stays usable at desktop and narrow viewports without horizontal overflow. The modal body scrolls inside the panel when the form is taller than the viewport.
- The edit form keeps all existing fields, field IDs, labels, hints, field order, and validation: name, visibility, owner pilot profile for ADMIN, latitude, longitude, elevation, flying types, website URL, and MADB ID. It keeps the existing linked-airfield rule that disables the Private option and shows the public note. Do not add a map picker or new fields.
- Preserve all existing edit behavior: the form starts with the current record values, **Save changes** stays disabled until an allowed draft change exists, server and field errors keep the dialog open with the draft, pending saves are single-flight, stale responses and navigation guards keep ignoring previous record work, and successful save refreshes the authoritative airfield record and permissions.
- When the dialog opens, move keyboard focus into the dialog, to the first enabled form control (`#edit-airfield-name` when it is enabled). Trap or keep normal modal keyboard traversal usable so Tab reaches every field and both actions.
- **Cancel**, the close button, Escape, and a backdrop click discard the draft, start no mutation request, close the dialog, and return focus to the **Edit details** icon when the caller may still edit. If a save request is pending, do not close the dialog or discard the draft through these actions; wait for the single-flight save to finish.
- After a successful save, close the dialog, refresh the authoritative record, and return focus to the **Edit details** icon when the refreshed record still allows editing. If the refreshed permissions remove editing, show no edit icon. The refreshed badges, coordinates, elevation, flying types, website icon, MADB link, and Aeroclub info remain authoritative.
- Do not render the old inline airfield edit panel below the map at any time. The map and detail sections remain visible behind the modal overlay. The airfield shares panel remains outside the modal and unchanged.
- Reusing or extracting code from `ResourceEditor.vue` is allowed only when all existing Add airfield behavior, fields, validation, map picker, and create behavior stay unchanged. The modal can also live in `ResourceDetailView.vue` with the shared modal classes. No new component file is required.
- Update `frontend/SPEC.md` for the airfield edit modal, dialog semantics, focus return, dismiss actions, and pending-save behavior. Update `docs/user-guide-content/admin.md` so the airfield edit step names the edit dialog and retains the **Edit details** icon wording. Keep capture names and scenario names unchanged; update capture targets and selectors in `frontend/tools/browser-check.mjs` from the inline edit panel to the modal form.
- Prerequisites: None.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T27.md`
- `harness/tickets/done/Feature-T27.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `docs/user-guide-content/admin.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`

The frontend source and test paths are covered by the built-in `frontend/src/` allowance. The three listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `airfield-edit-modal-open-save-cancel-focus`: update the airfield edit tests in `frontend/src/features/resources/airfieldCoordinates.test.ts`. Locate the edit control by accessible name `Edit details`. After activation, assert a visible `role="dialog"` element with `aria-modal="true"` and accessible name `Edit airfield`, assert all existing edit fields are populated from the record inside that dialog, and assert no inline airfield edit panel or form exists outside the dialog. Assert focus moves into the dialog on open. Assert **Cancel**, the close button, Escape, and backdrop click each close the dialog, discard the draft, start no airfield PUT request, and restore focus to the edit icon. Assert a successful save sends the same update payload, closes the dialog, refreshes the authoritative airfield values, and restores focus to the edit icon while editing remains permitted. Assert a server error or field error keeps the dialog open with the draft and error text, and **Save changes** stays disabled until an allowed change exists. Retain the existing pending-save and stale-response regressions.
- `airfield-edit-modal-linked-visibility-and-aeroclub`: update `frontend/src/features/resources/airfieldAeroclub.test.ts`. Open the edit dialog for a linked airfield. Assert the Private option is disabled and the public note appears inside the dialog. Keep the existing Aeroclub popover and read-only checks passing, and assert the dialog and popover do not add sync, edit, or external-request behavior.
- `airfield-edit-modal-permissions-and-shares`: update `frontend/src/features/resources/airfieldShares.test.ts`. Keep the read-only caller check for no **Edit details** button. Assert the share panel, share loading, later-page recipients, grant, cancel, revoke, error, retry, and stale-response behavior remain unchanged while the edit modal opens and closes.
- Browser check updates in `frontend/tools/browser-check.mjs`:
  - `ADMIN: shared airfield create and edit`: activate the header edit icon by accessible name and assert the edit form is in a modal dialog with `role="dialog"`, `aria-modal="true"`, title `Edit airfield`, and focusing inside the dialog. Assert no inline edit panel appears below the map. Verify the metadata draft values, keyboard Tab to **Cancel**, Enter cancel with zero mutation requests, focus return to the edit icon, successful save and authoritative refresh, and focus return after save. Verify the dialog overlay covers the viewport and the modal body is usable at desktop and narrow viewports without horizontal overflow.
  - `ADMIN: airfield-share-keyboard-grant-cancel-revoke`: replace inline edit-panel selectors with modal selectors. Keep the share select and edit-form select style comparisons against `#edit-airfield-name`, the narrow-viewport checks, cancel without mutation, and focus return.
  - Update the airfield edit interactions in `runManualDevAirfieldMetadataCheck` and `runManualDevAirfieldPrivacyCheck` to locate and close the modal dialog. Keep every existing assertion and the zero-MADB-request check.
  - Update the `admin-airfield-edit-form` capture definition target from `.edit-panel form` to the modal form or dialog body. Do not rename the capture. Keep the capture visible in the generated admin guide.
  - Keep the read-only `PILOT` and `VIEWER` airfield map checks unchanged and passing.
- `airfield-modal-documentation-review`: review `frontend/SPEC.md` and `docs/user-guide-content/admin.md` against the implemented behavior. Verify no stale text describes an inline airfield edit form below the map or an edit form without dialog semantics. Record the review evidence in the handoff.

Standard project checks:

- From `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The configured browser check uses the documented local environment (root `.env`, installed dependencies, and Chrome) and runs `node tools/browser-check.mjs`; it does not install packages. The `make browser-check-container` target builds an image and runs `npm ci`; do not use it unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- No backend, API annotation, OpenAPI generation, or frontend API type generation is required because no API contract changes.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`.
- Audit the final changed-path list. Only the declared implementation paths may change. Confirm no backend, API contract, generated type, dependency, airfield detail summary, share panel, other resource detail view, or unrelated file changed.

## One-time manual verification

None. The component tests and the configured real-browser check cover dialog semantics, focus, cancel, save, layout, and viewport behavior. If the required browser check cannot run in the environment, report the exact command and failure; do not claim visual verification.

## Acceptance criteria

1. An eligible caller who activates the airfield **Edit details** icon sees the existing edit form in a modal dialog titled `Edit airfield` instead of an inline form below the map. Ineligible callers still see no edit icon. `airfield-edit-modal-open-save-cancel-focus` and the browser checks verify this.
2. The dialog keeps all existing airfield fields, validation, linked-airfield visibility rule, draft retention, error display, pending-save, and stale-response behavior. Save refreshes the authoritative airfield and returns focus to the edit icon when editing remains permitted; permission loss removes the icon. `airfield-edit-modal-open-save-cancel-focus`, `airfield-edit-modal-linked-visibility-and-aeroclub`, `airfield-edit-modal-permissions-and-shares`, and the browser checks verify this.
3. Cancel, Close, Escape, and backdrop click discard the draft, send no mutation request, close the dialog, and return focus to the edit icon. Focus moves into the dialog when it opens. A pending save is not interrupted by a dismiss action. `airfield-edit-modal-open-save-cancel-focus` and the browser checks verify this.
4. The modal overlay covers the viewport and stays usable without horizontal overflow at desktop and narrow widths. The airfield share panel, detail summary, map, history, and all other resource detail views keep their existing behavior. The browser checks verify this.
5. `frontend/SPEC.md` and `docs/user-guide-content/admin.md` match the modal behavior with no contradictory statements. The `admin-airfield-edit-form` capture keeps its name and shows the modal. Frontend typecheck, tests, production build, and the configured browser check pass.

## Optional: Specification changes

`frontend/SPEC.md` and `docs/user-guide-content/admin.md` may change as described above. Keep other specification sections consistent and do not change backend or shared product rules that do not conflict with this UI.
