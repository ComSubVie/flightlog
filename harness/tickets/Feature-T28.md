# Feature-T28. Simplify pilot, model, battery, and flight detail pages

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "docs/user-guide-content/admin.md",
    "docs/user-guide-content/pilot.md",
    "frontend/SPEC.md",
    "frontend/src/features/resources/ResourceDetailView.vue",
    "frontend/src/features/resources/batteryVisit.test.ts",
    "frontend/src/features/resources/flightCorrection.test.ts",
    "frontend/src/features/resources/modelPilotSharing.test.ts",
    "frontend/src/features/resources/modelTypeAndImage.test.ts",
    "frontend/src/features/resources/resourceDetailLayout.test.ts",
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

The pilot, model, battery, and flight detail pages still show internal numeric identifiers and use a large **Edit details** text button with an inline form below the detail content. The owner wants the same kind of detail-page simplification already made for airfields in Feature-T26. Pilots, models, batteries, and flights should not show internal IDs. Each editable detail header should show a small edit button next to the name instead of the text button, and the edit form should open in a modal dialog instead of an inline form.

## Scope and contract

- This ticket changes only the `/pilots/:id`, `/models/:id`, `/batteries/:id`, and `/flights/:id` detail views and their edit flows. Do not change airfield detail behavior from Feature-T26 or Feature-T27. Do not change lists, maps, dashboards, selectors, share labels, API contracts, backend behavior, authorization, validation, or stored data.
- Remove internal numeric identifiers from those four detail views:
  - Do not render the `.detail-back-row` record marker `RECORD / <padded-id>` for pilots, models, batteries, or flights. Keep the airfield record marker unchanged.
  - Remove the `Profile ID` detail cell from pilot detail. Remove the `Model ID` detail cell from model detail.
  - Flight detail must not use a numeric heading such as `Flight 0010`. Use the literal heading `Flight` and keep the existing takeoff date and duration subtitle.
  - Battery detail has no ID cell today. Keep its detail cells unchanged and remove only its numeric record marker.
  - Do not render numeric ID fallback labels in detail content. Replace missing related names with `Unnamed pilot`, `Unnamed model`, or `Unnamed airfield`, matching the existing name-map fallbacks. Keep `Hidden airfield` for a redacted flight airfield. Do not show `Pilot #<id>`, `Model #<id>`, `Airfield #<id>`, or any other numeric record identifier in the detail page text.
- Keep the current detail data and behavior: names, descriptions, managers, model type and image, battery compatibility guide, battery charge and weight metadata, flight pilot/model/airfield/takeoff/duration/takeoff-landing count/batteries/connection mode/event, related rows, comments, audit history, maintenance, charges, permissions, loading, error, retry, and stale-response guards.
- For each of the four detail views, replace the text **Edit details** button with a small icon-only button in the detail header next to the name or title. Use the same pencil icon, `detail-header-icon` presentation, right-aligned header placement, and hover/focus tooltip behavior as the airfield header edit icon. The button has type `button`, accessible name `Edit details`, and a tooltip with text `Edit details` that shows on pointer hover and keyboard focus and hides on pointer leave, blur, or Escape. Hide the button for callers without edit permission and while the edit modal is open.
- Keep the existing `.detail-heading .detail-title h1 + p` subtitle structure. Place the new header button without breaking `h1` and `p` adjacency, because browser checks read detail subtitles through that selector.
- Remove the old **Edit details** text button from the `Manage this <resource>` panel. Keep the remaining management controls with their existing permissions and behavior:
  - Models keep the **Change status** select (`#model-status-quick`) and the ADMIN **Edit pilot associations** button and dialog.
  - Pilots keep the ADMIN manager-assignment controls.
  - Active batteries keep the retire row and action.
  - Flights have no remaining management controls, so remove the empty manage panel for flights.
  - Do not render an empty manage panel or section heading when all its actions are hidden. Viewers and other read-only callers must not see these management controls.
- Selecting the header edit icon opens the existing edit form in a modal dialog. Use the shared modal presentation (`modal-backdrop`, `modal-panel`, role `dialog`, `aria-modal="true"`, a labelled title, a close button with accessible name `Close form`, **Cancel**, and **Save changes**. The accessible dialog titles are `Edit pilot`, `Edit model`, `Edit battery`, and `Edit flight`. The overlay covers the viewport and must not be clipped or displaced by the page-entry animation or page content. The modal body scrolls inside the panel when needed, and the dialog is usable at desktop and narrow widths without horizontal overflow.
- Keep all existing edit fields, field IDs, labels, hints, validation, and payloads inside the modal. Preserve model image replacement and default-image reset, flight hidden-airfield handling and connection-mode preservation, battery metadata fields, pilot registration/description fields, draft-change Save enabling, server and field error retention, pending single-flight saves, permission-revocation handling, and stale-response guards. Do not add new fields or map pickers.
- When the modal opens, move keyboard focus to the first enabled edit field: `#edit-pilot-name`, `#edit-model-name`, `#edit-battery-name`, or `#edit-flight-takeoff`. Tab traversal must reach every field, Cancel, and Save changes.
- **Cancel**, the close button, Escape, and a backdrop click discard the draft, start no mutation request, close the modal, and return focus to the header edit icon. If a save request is pending, do not close the modal or discard the draft through these actions.
- After a successful save, close the modal, refresh the authoritative detail and related data as today, and return focus to the header edit icon when editing remains permitted. If permissions are revoked, close the modal and show no edit icon. A failed save keeps the modal open with the draft and error while the record remains selected.
- Use the shared modal classes inside `ResourceDetailView.vue`; do not change `ResourceEditor.vue` create behavior in this ticket. No new component file is required. Keep the edit modal implementation independent of airfield detail behavior.
- Update `frontend/SPEC.md` for the four detail pages: no internal IDs, nonnumeric flight heading, header edit icon, retained management controls, and modal edit behavior with focus, cancel, and save end states. Update `docs/user-guide-content/admin.md` and `docs/user-guide-content/pilot.md` so pilot, model, and flight edit steps name the **Edit details** icon and dialog. Keep capture names and scenario names unchanged. Update capture targets and selectors in `frontend/tools/browser-check.mjs` from the inline edit panel to the modal dialog.
- Prerequisites and ordering: None. Feature-T27 separately moves the airfield edit form to a modal in the same view. Preserve airfield behavior and tests unchanged; if both tickets run, implement Feature-T27 first or keep its airfield behavior intact.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T28.md`
- `harness/tickets/done/Feature-T28.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `docs/user-guide-content/admin.md`
- `docs/user-guide-content/pilot.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`

The frontend source and test paths are covered by the built-in `frontend/src/` allowance. The four listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `resource-detail-no-internal-ids`: add `frontend/src/features/resources/resourceDetailLayout.test.ts`. Render pilot detail with a profile ID, model detail with a model ID, battery detail with a battery ID, and flight detail with a flight ID. Assert the visible detail header, back row, and detail grid contain no `RECORD /`, `Profile ID`, `Model ID`, `Pilot #`, `Model #`, `Airfield #`, or numeric flight heading, and no visible padded record id for those records. Assert the human-readable fields remain. Assert flight detail has the heading `Flight` with its takeoff date and duration subtitle. Assert a redacted flight airfield still renders `Hidden airfield`. Assert missing related names use `Unnamed pilot`, `Unnamed model`, and `Unnamed airfield` without numeric IDs.
- `resource-detail-header-edit-icon-and-h1-p`: in `frontend/src/features/resources/resourceDetailLayout.test.ts`, render each of the four editable detail views and assert the header contains an icon-only button with accessible name `Edit details` and the tooltip text `Edit details` shown on hover/focus and hidden on pointer leave, blur, and Escape. Assert the button is next to or right-aligned in the title header, hides while editing, and is absent for read-only callers. Assert `.detail-heading .detail-title h1 + p` remains adjacent for all four kinds. Assert no old **Edit details** text button remains, and assert the old inline form is not rendered outside the modal.
- `resource-detail-edit-modal-behavior`: in `frontend/src/features/resources/resourceDetailLayout.test.ts`, open each edit modal from the header icon. Assert a `role="dialog"` with `aria-modal="true"` and the exact accessible title, focus moved to the first enabled field, and fields prefilled from the record. Assert Cancel, Close, Escape, and backdrop click each close the dialog, start no mutation request, and return focus to the edit icon. Assert a successful save closes the dialog, refreshes authoritative values, and returns focus to the edit icon when editing remains permitted. Assert a failed save keeps the modal open with the draft and error, Save stays disabled while the draft matches the record and enables after an allowed change, and a revoked permission closes the modal and removes the edit icon. Retain pending-save and stale-response checks.
- `resource-detail-retained-management-controls`: in `frontend/src/features/resources/resourceDetailLayout.test.ts`, assert model detail keeps the status select and ADMIN pilot-association action, pilot detail keeps ADMIN manager assignment, active battery detail keeps the retire action, and flight detail renders no empty manage panel. Assert viewers see no edit icon and no remaining management controls.
- Existing test updates:
  - `frontend/src/features/resources/batteryVisit.test.ts`: replace `RECORD / 0012` assertions with assertions that the numeric record marker is absent and the loading state is still visible. Update edit open, save, cancel, and stale-response tests to use the header icon by accessible name and the modal dialog. Keep the A-to-B-to-A stale charge and stale edit regressions.
  - `frontend/src/features/resources/flightCorrection.test.ts`: locate the edit control by accessible name `Edit details`, open and submit the modal form, and assert dialog focus and focus return. Keep the permission, later pilot page, hidden airfield, count default, connection mode, cancel no-request, failed-save draft retention, 403 revocation, query preservation, pending navigation, and stale-response checks.
  - `frontend/src/features/resources/modelTypeAndImage.test.ts`: update edit triggers and form selectors to the header icon and modal dialog. Assert `Model ID` is not displayed. Keep model image, guide, battery metadata, charge history, and required field tests passing.
  - `frontend/src/features/resources/modelPilotSharing.test.ts`: update the `Edit details` text check to the accessible header icon and modal. Keep association loading, late-page pilot, duplicate-name, Cancel, permission, and pilot shared-model list tests passing. Assert pilot detail does not display `Profile ID` and edit is available only when permitted.
- Browser check updates in `frontend/tools/browser-check.mjs`:
  - Every existing pilot, model, battery, and flight detail edit/correction scenario must locate **Edit details** by accessible name, including `managed profile edit`, `model create, edit, and status`, `compatibility-browser-journey`, `flight and related histories`, `flight-editor-permission-and-refresh`, `flight-editor-keyboard-cancel`, `flight-editor-pending-navigation`, `flight-correction-revocation`, `common flight-log tasks`, `model create and edit`, `battery create and charge`, `record a flight`, `correct a flight and handle overlap`, `change model status`, and `retire a charged battery`. Update `.edit-panel` and `form.form-grid` selectors to the modal dialog and its form. Assert the header icon opens the modal, focus enters the modal, Cancel and Escape close with no mutation and restore focus to the icon, and successful saves refresh authoritative data and restore focus. Update focus helpers so they recognize icon-only buttons by `ariaLabel` instead of `innerText`.
  - Add detail no-ID assertions in `PILOT: browse all resource details` and `VIEWER: browse, back navigation, and read-only controls`, and in the relevant detail scenarios. Assert no `RECORD /`, `Profile ID`, `Model ID`, `Pilot #`, `Model #`, `Airfield #`, or numeric flight title appears for these four kinds. Keep airfield `Airfield ID` behavior unchanged. Assert viewers see no header edit icon.
  - Extend a modal layout check (for example in `ADMIN: resource-detail-dialogs` or a focused new scenario) to open representative pilot/model/battery/flight edit modals at desktop and narrow viewports. Assert the dialog covers and stays inside the viewport, the modal body scrolls, fields and actions are reachable, and there is no horizontal page overflow.
  - Update the six guide capture definitions `admin-pilot-profile-edit-form`, `admin-model-edit-form`, `admin-flight-correction-form`, `pilot-profile-edit-form`, `pilot-model-edit-form`, and `pilot-flight-correction-form` to target the modal form or dialog body. Keep all capture names and scenario names unchanged so `frontend/tools/user-guide.node-test.mjs` keeps passing.
  - Preserve existing file download, import, export, map, charge, maintenance, comment, audit, pending, and stale-response scenarios.
- `resource-detail-documentation-review`: review `frontend/SPEC.md`, `docs/user-guide-content/admin.md`, and `docs/user-guide-content/pilot.md` against the implemented behavior. Verify no stale text describes the old **Edit details** text button, inline edit form, or displayed profile/model IDs. Record the review evidence in the handoff.

Standard project checks:

- From `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The configured browser check uses the documented local environment (root `.env`, installed dependencies, and Chrome) and runs `node tools/browser-check.mjs`; it does not install packages. The `make browser-check-container` target builds an image and runs `npm ci`; do not use it unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- No backend, API annotation, OpenAPI generation, or frontend API type generation is required because no API contract changes.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`.
- Audit the final changed-path list. Only the declared implementation paths may change. Confirm no backend, API contract, generated type, dependency, airfield detail, list, map, dashboard, selector, or unrelated file changed. Existing airfield tests remain unchanged and pass as part of `npm test`.

## One-time manual verification

None. The component tests and the configured real-browser check cover the no-ID content, header icon, modal semantics, focus, cancel, save, permissions, layout, and viewport behavior. If the required browser check cannot run in the environment, report the exact command and failure; do not claim visual verification.

## Acceptance criteria

1. Pilot, model, battery, and flight detail pages show no internal numeric record identifiers: no back-row record marker, no Profile ID or Model ID cell, no numeric flight title, and no numeric ID fallback labels. Flight detail uses the heading `Flight` with its existing date and duration subtitle; hidden airfields remain `Hidden airfield`. `resource-detail-no-internal-ids` and the browser checks verify this.
2. Each of the four detail views shows a small header icon-only button with accessible name `Edit details` next to the name when the caller may edit, with a hover/focus tooltip. It is hidden while editing and absent for ineligible callers. The old text **Edit details** button and inline form are removed, and `h1 + p` subtitle adjacency is preserved. `resource-detail-header-edit-icon-and-h1-p` and the browser checks verify this.
3. Selecting the header icon opens the existing edit fields in a modal dialog with the correct accessible title. Focus moves into the dialog, Cancel/Close/Escape/backdrop discard the draft with no mutation and return focus to the icon, and successful save refreshes authoritative data and returns focus. Pending saves, errors, draft retention, validation, permission revocation, and stale responses remain intact. `resource-detail-edit-modal-behavior`, the updated existing component tests, and the browser checks verify this.
4. Models keep status and ADMIN pilot-association controls, pilots keep ADMIN manager assignment, active batteries keep retirement, and flights have no empty manage panel. Viewers see no edit icon and no management controls. `resource-detail-retained-management-controls` and the browser checks verify this.
5. The edit modal fits desktop and narrow viewports without horizontal overflow and scrolls inside the panel. Airfield detail behavior, lists, maps, dashboards, selectors, transfers, charges, maintenance, comments, and history remain unchanged. The browser checks verify this.
6. `frontend/SPEC.md`, `docs/user-guide-content/admin.md`, and `docs/user-guide-content/pilot.md` match the new behavior with no contradictory statements. All guide captures keep their names and show the modal. Frontend typecheck, tests, production build, and the configured browser check pass.

## Optional: Specification changes

`frontend/SPEC.md`, `docs/user-guide-content/admin.md`, and `docs/user-guide-content/pilot.md` may change as described above. Keep other specification sections consistent and do not change backend or shared product rules that do not conflict with this UI change.
