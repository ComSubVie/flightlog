# Feature-T26. Simplify airfield detail layout and controls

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
    "frontend/src/style.css",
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

The airfield detail page shows too much information in large blocks, and several controls look inconsistent with the rest of the interface. The owner requested: “When viewing an Airfield there is a lot of unnecessary information displayed. `Owner profile`, `Visibility` and `Airfield ID` can be small badges instead of big labels. `Latitude` and `Longitude` could be displayed in a single labels. Between those labels and the `Website` is no space - also the website doesn’t need to be a full width label, a simple „Internet-Icon“ with mouseover should work as well. If the Airfield is linked with an Aeroclub ID, it doesn’t need to display all values, instead show an info symbol with a small mouseover with data. „Manage this Airfield - edit details“ should also be a small edit icon (probably on top, right aligned next to the airfield name). The „Share with pilot profile“ pulldown doesn’t match the UI layout of the rest of the interface. Also when editing the airfield, the „Visibility“ and „Owner pilot profile“ pulldowns don’t match the overall UI layout.”

Make the airfield detail summary compact and consistent without changing airfield data, permissions, validation, or API behavior.

## Scope and contract

- This ticket changes the `/airfields/:id` detail view, the airfield create/edit select controls, and the shared select presentation in `frontend/src/style.css`. The owner approved the shared select rule applying to other form selects app-wide, as recorded in the product-owner decision below. Do not change the airfield register, list view, map overview, maps, other flight/battery/model/pilot detail layouts beyond that shared select presentation, API, backend, authorization, validation, or data. Other resource detail views keep their existing Manage section and text **Edit details** button.
- Product-owner decision, 2026-12-15: The owner reviewed Evaluator pass 1 finding F1 and wrote: “I don't see any evidence screenshots. The selects in the other UI elements are also wrongly styles, at least in "Add Model" the pull-downs look too small. So for finding F1 it is ok to leave it unscoped.” The shared `select.form-control` styling in `frontend/src/style.css` may therefore remain global and apply to other form selects app-wide. Do not require scoping it to only the named airfield selects. This decision changes the preservation wording below only for that shared select presentation.
- Remove `Owner profile`, `Visibility`, and `Airfield ID` from the airfield detail grid. Show them as compact inline badges in the airfield detail header near the airfield name. Keep the existing values and fallbacks: `ADMIN only` or the pilot name/profile for the owner, the humanized visibility, and the numeric airfield ID. Each badge exposes an accessible name containing the field label and value, using the exact forms `Owner profile: <value>`, `Visibility: <value>`, and `Airfield ID: <value>`, and still shows the value to sighted users. Reuse existing high-contrast text and background tokens; do not introduce new color pairs. The badges wrap cleanly at narrow widths and do not cause horizontal page overflow.
- Replace the separate Latitude and Longitude detail cells with one `Coordinates` detail cell. Its value shows `<latitude>, <longitude>` in that order, using the exact stored numbers with no rounding, conversion, clamping, or reordering. Keep the Elevation and Flying types cells. Exact polar values remain readable.
- Add visible vertical spacing of at least 10 CSS pixels between the compact airfield summary or detail grid and the next section or panel. Adjacent panels and labels no longer touch. This fixes the missing space between the labels and the Website area.
- Remove the full-width Website cell. When a safe website URL exists, show a compact icon-only external link in the airfield header metadata area. The link has the accessible name `Website: <url>` and a tooltip that shows the full URL on pointer hover and keyboard focus. The tooltip is linked with `aria-describedby` and is hidden again on pointer leave, blur, or Escape. Keep the existing safe URL validation, `target="_blank"`, and `rel="noopener noreferrer"`. Viewing the page must not send a request to the website. If no safe website exists, show no website icon. Keep the existing MADB link and its safe external navigation unchanged. The external-links panel appears only when the MADB link exists or when both links are absent and the existing `No external links recorded.` fallback is shown; do not render an empty panel when only the website icon is present.
- Remove the always-visible `Aeroclub source` panel. For a linked airfield, show a compact info icon button in the airfield header metadata area with the accessible name `Aeroclub source details`. The control opens a tooltip/popover on pointer hover and keyboard focus and toggles with click, Enter, or Space. It shows the same read-only data as the old panel: the club ID, optional `vereinsnummer` and `zvr`, the two candidate links when safe as external links with `target="_blank"` and `rel="noopener noreferrer"`, the last-synchronized baseline name and coordinates, and the statement that a linked airfield is always public. Unsafe links are not rendered as links. The popover has the accessible name `Aeroclub source`, sets `aria-expanded` and `aria-controls` on its trigger, stays open while the pointer or keyboard focus is inside the trigger or popover, and closes on pointer leave, focus leaving both, Escape (returning focus to the trigger), or a second toggle. It has no edit controls and no sync or source-fetch action. Opening it must not send an application or external request. An unlinked airfield shows no info control or panel.
- For an airfield the caller may edit, remove the read-only `Manage this airfield` section and its text button. Show a small icon-only button in the airfield detail header, right-aligned on the same row as the airfield name, with the accessible name `Edit details` and a hover/focus tooltip `Edit details`. Hide or disable the icon while the edit form is open. Activating it opens the existing airfield edit form with all existing fields, validation, linked-airfield visibility rule, draft retention, error handling, and Save enabled/disabled behavior. Successful save refreshes the authoritative record and returns focus to the edit icon. Cancel discards the draft, makes no mutation request, and returns focus to the edit icon. A caller without edit permission sees no edit icon. Do not change other resource detail views.
- Update the airfield select controls to match the shared form controls: `#airfield-share-pilot`, `#edit-airfield-visibility`, `#edit-airfield-owner`, and the Airfield creation `#airfield-visibility` and `#airfield-owner` selects. They use the same font, font size, text color, background, border, border radius, minimum height, padding, and focus ring as adjacent form text inputs. Replace the browser-native dropdown appearance with a consistent application dropdown indicator. The owner-approved shared rule in `frontend/src/style.css` may also apply that presentation to other `.form-control` selects app-wide; do not scope it away from them. In the `Pilot shares` panel, place the `Share with pilot profile` label above its select like other labeled form fields and align the select and action buttons on one row beneath it; narrow layouts wrap without overflow. Keep all existing share options across all pilot pages, loading, empty, error, retry, grant, cancel, revoke, focus restoration, and stale-response behavior.
- Keep the new badges, coordinates, links, Aeroclub info, and edit availability derived from the current authoritative airfield record. After a successful save, refresh all of these values from the server. Existing loading, error, pending, and stale-response behavior remains intact.
- Update `frontend/SPEC.md` for the compact airfield detail summary, the website icon link and its accessible tooltip, the Aeroclub info control in place of the always-visible panel, and the consistent select presentation. Update `docs/user-guide-content/admin.md` to name the **Edit details** icon. Do not change product, backend, or developer-guide rules that do not conflict with this UI.
- Exclusions: no API or schema changes, no backend tests, no OpenAPI or generated type changes, no new dependencies, no list or map redesign, no general application redesign beyond the owner-approved shared select presentation, no external provider requests, and no Aeroclub edit or sync controls. Preserve existing authorization, sharing, validation, and airfield data behavior.
- Prerequisites: None.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T26.md`
- `harness/tickets/done/Feature-T26.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `docs/user-guide-content/admin.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`

The frontend source, style, and test paths are covered by the built-in `frontend/src/` allowance. The three listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `airfield-summary-badges-and-coordinates`: update `frontend/src/features/resources/airfieldCoordinates.test.ts`. Render an airfield with an owner, visibility, ID, non-zero coordinates, elevation, and flying types. Assert the header badges expose `Owner profile: <value>`, `Visibility: <value>`, and `Airfield ID: <value>` and still show their values. Assert the detail grid has no `Owner profile`, `Visibility`, `Airfield ID`, `Latitude`, or `Longitude` cells. Assert exactly one `Coordinates` cell shows the exact latitude, comma, space, and longitude in that order. Assert Elevation and Flying types remain. Assert the ownerless fallback is `ADMIN only` and a missing pilot name falls back to `Pilot profile #<id>`. Assert the read-only airfield view has no `Manage this airfield` heading or text edit button.
- `airfield-detail-exact-polar-coordinates`: in `frontend/src/features/resources/airfieldCoordinates.test.ts`, verify a polar airfield with latitude `90` and longitude `-180` renders `90, -180` in the single `Coordinates` cell with both values exact and in order.
- `airfield-edit-icon-save-cancel-focus`: update the airfield edit, save, and cancel tests in `frontend/src/features/resources/airfieldCoordinates.test.ts`. Locate the edit control by its accessible name `Edit details`, not visible text. Assert the control is in the airfield header and absent for a caller without edit permission. Assert activating it opens the existing edit form. Assert cancel and successful save both return focus to the icon, cancel starts no mutation request, drafts remain on errors, and the refreshed badges, coordinates, elevation, types, website icon, MADB link, and Aeroclub info data come from the authoritative server response. Retain the existing pending and stale-response regressions in this file.
- `airfield-website-icon-and-tooltip`: update the website link assertions in `frontend/src/features/resources/airfieldCoordinates.test.ts`. Assert no full-width Website cell remains. Assert a safe website URL renders an icon-only link with accessible name `Website: <url>`, `target="_blank"`, and both `noopener` and `noreferrer`. Assert pointer hover and keyboard focus show a tooltip containing the full URL, and pointer leave, blur, and Escape hide it. Assert unsafe URLs render no website icon or link. Assert the MADB link keeps its safe external behavior. Assert viewing the airfield sends no request to either external site.
- `airfield-aeroclub-info-control`: update `frontend/src/features/resources/airfieldAeroclub.test.ts`. Assert a linked airfield shows the `Aeroclub source details` info button and does not show the full Aeroclub panel before the control opens. Assert hover, focus, and keyboard activation open the popover with club ID, baseline name and coordinates, the always-public statement, the safe ODA link as an external link, and no unsafe homepage link. Assert the control has no edit or sync actions and opens with no request. Assert Escape closes it and returns focus to the trigger, and pointer leave or focus leaving both parts closes it. Assert an unlinked airfield has no info control. Keep the linked edit-form test that disables the Private option and shows the public note.
- `airfield-share-select-and-form-controls`: update `frontend/src/features/resources/airfieldShares.test.ts` so the read-only case checks for no button with accessible name `Edit details`. Keep all share-loading, later-page, grant, cancel, revoke, error, and stale-response tests passing. In `frontend/src/features/resources/ResourceDetailView.vue`, assert the `Share with pilot profile` label stays associated with `#airfield-share-pilot` and sits above the select. In the browser checks below, compare computed styles and geometry for `#airfield-share-pilot`, `#edit-airfield-visibility`, `#edit-airfield-owner`, `#airfield-visibility`, and `#airfield-owner` against an adjacent text input and assert matching height, font, color, background, border, radius, focus ring, and dropdown indicator. Assert the share label is above the select and the row does not overflow at narrow widths.
- Browser check updates in `frontend/tools/browser-check.mjs`:
  - `ADMIN: shared airfield create and edit`: update the detail assertions for header badges, the single `Coordinates` cell with exact ordered values, the header edit icon with accessible name `Edit details`, the website icon link with safe attributes and a real hover/focus tooltip, the preserved MADB link, and a measured vertical gap of at least 10 CSS pixels between the summary or detail grid and the next section. Verify the edit icon is right-aligned in the airfield heading, save and cancel restore focus to it using accessible-name checks, and the polar detail shows `90, -180` in the single coordinates cell without a false map marker. Verify no horizontal overflow and usable controls at desktop and narrow viewports.
  - `PILOT: browse all resource details` and `VIEWER: browse, back navigation, and read-only controls`: update the `verifyAirfieldMaps` assertions so the read-only roles find no edit button by accessible name and still see exact coordinates and the map contract. Keep the guards against map writes and requests.
  - `ADMIN: airfield-share-keyboard-grant-cancel-revoke`: update the shared-recipient read-only check to detect an edit button by accessible name, and verify the share select and the airfield create/edit selects match the adjacent form controls. Keep the keyboard grant, cancel, revoke, and focus assertions and the no-mutation checks.
  - Update the airfield checks in `runManualDevAirfieldMetadataCheck` and `runManualDevAirfieldPrivacyCheck` so they use the new header edit icon, single coordinates cell, website icon link, and accessible names. Keep every existing assertion and the zero-MADB-request check. Do not rename existing scenarios or captures; `frontend/tools/user-guide.node-test.mjs` depends on their names.
- `airfield-documentation-review`: review `frontend/SPEC.md` and `docs/user-guide-content/admin.md`. Verify no stale instruction requires a full-width Website cell or always-visible `Aeroclub source` panel. Verify the admin guide names the **Edit details** icon for airfields. Record any manual prose review evidence in the handoff.

Standard project checks:

- From `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The configured browser check needs the documented local environment (root `.env`, installed dependencies, and Chrome). The `make browser-check-container` target builds an image and runs `npm ci`; do not use it unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- No backend, API annotation, OpenAPI generation, or frontend API type generation is required because no API contract changes.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`.
- Audit the final changed-path list: only the declared implementation paths may change. Confirm no backend, API contract, generated type, dependency, list view, map, or unrelated file changed. Existing tests for other resource detail views (including `frontend/src/features/resources/modelTypeAndImage.test.ts` and `frontend/src/features/resources/batteryVisit.test.ts`) remain unchanged and pass as part of `npm test`.

## One-time manual verification

None. The component tests and the configured real-browser check cover the requested visual, tooltip, focus, and layout behavior. If the required browser check cannot run in the environment, report the exact command and failure; do not claim visual verification.

## Acceptance criteria

1. The airfield detail page shows compact Owner profile, Visibility, and Airfield ID header badges and one exact `Coordinates` cell, keeps elevation and flying types, and separates the summary from the next section by visible spacing. `airfield-summary-badges-and-coordinates` and `airfield-detail-exact-polar-coordinates` verify this. The header and controls have no horizontal overflow at narrow widths.
2. The website renders as an accessible icon-only external link with a hover/focus URL tooltip and no external request; the MADB link keeps its behavior. `airfield-website-icon-and-tooltip` and the browser checks verify this.
3. A linked Aeroclub airfield shows the accessible info control and popover with the same read-only data and safe links, no full panel, and no edit or sync controls; unlinked airfields show nothing. `airfield-aeroclub-info-control` and the browser checks verify this.
4. Eligible users see a small header edit icon with accessible name `Edit details`; the read-only Manage section is removed. Save and cancel restore focus to the icon, cancel makes no mutation, refreshed data is authoritative, and other resource detail views keep their existing toggle. `airfield-edit-icon-save-cancel-focus` and the browser checks verify this.
5. The share, Visibility, and Owner pilot profile selects match the shared form-control appearance and label layout, and existing share and airfield form behavior remains unchanged. `airfield-share-select-and-form-controls` and the browser checks verify this.
6. `frontend/SPEC.md` and `docs/user-guide-content/admin.md` match the new UI with no contradictory statements. Frontend typecheck, tests, production build, and the configured browser check pass.
7. No backend, API contract, generated type, dependency, list view, map, authorization, or other unrelated behavior changes beyond the owner-approved shared select presentation. Behavior outside the declared scope remains unchanged.

## Specification changes

Update only `frontend/SPEC.md` for the compact airfield detail summary, the website icon link and tooltip, the Aeroclub info control in place of the always-visible panel, and the consistent select presentation. Update `docs/user-guide-content/admin.md` to name the **Edit details** icon. No `docs/SPEC.md`, `backend/SPEC.md`, `backend/DEV-GUIDELINES.md`, or API contract changes are in scope.
