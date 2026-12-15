# Bug-T17. Use consistent select control sizing and styling

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "frontend/SPEC.md",
    "frontend/src/features/dataTransfer/DataTransferView.vue",
    "frontend/src/features/resources/ResourceListView.vue",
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

On the Flights tab, the four filter pulldown selects (`Filter by pilot`, `Filter by model`, `Filter by airfield`, and `Filter by battery`) look much smaller than the buttons beside them. Those selects use the `.filter-select` style (36px minimum height, 11px font, browser-native dropdown chrome), while the shared `.button` controls use a 40px minimum height and 12px font. Other selects have the same problem: `.filter-select` is used for the flight export format, the model status control, pilot manager selection, and account role selectors, while the import-mode, import-format, and backup-mode selects have no shared control class at all. The result is an inconsistent select presentation across the application. The owner requested the Flights filters to use the same UI layout size as adjacent controls and asked to check all other select menu items for the same style.

## Scope and contract

- This ticket fixes select control presentation across the application. It changes only select styling, the Flights filter row sizing, and the related documentation and browser checks. Do not change API contracts, backend behavior, validation, data, filter semantics, pagination, form submission payloads, labels, accessible names, or permissions.
- Use the existing shared form-control select presentation as the baseline. The baseline is the computed `select.form-control` presentation from `frontend/src/style.css` and the `.form-control` text-input presentation: minimum height 40px, font-size 12px, matching font family, font weight, line height, text color `#26352b`, background `#fff`, 1px `#dce3dc` border, 4px radius, 9px vertical and 11px horizontal padding, the existing focus ring and border color, `appearance: none`, and the existing application chevron background image with right-positioned indicator. The comparison baseline for the Flights filter row is the existing `.button` control size (minimum height 40px, font-size 12px) held at the same viewport, browser, zoom, focus state, and loaded font assets.
- Apply the shared single-line select presentation to every single-line select control in the application, including the select controls that currently use `.filter-select` and the select controls that currently have no class:
  - In `frontend/src/features/resources/ResourceListView.vue`: the four Flights filter selects (`Filter by pilot`, `Filter by model`, `Filter by airfield`, `Filter by battery`), `#flight-export-format`, `#flight-import-mode`, and `#flight-import-format`.
  - In `frontend/src/features/resources/ResourceDetailView.vue`: `#model-status-quick`, the manager select, the airfield share select, and all edit-form selects. The edit-form and airfield selects already use `.form-control`; keep their Feature-T26 shared presentation.
  - In `frontend/src/features/users/UserManagementView.vue`: the role select, the pilot manager select, and `#edit-role`.
  - In `frontend/src/features/dataTransfer/DataTransferView.vue`: `#backup-mode`.
  - In `frontend/src/features/resources/ResourceEditor.vue`: continue to use the shared `.form-control` select presentation for all create-form selects, including the airfield selects covered by Feature-T26.
- In the Flights filter row, make the four filter selects, the two filter date inputs `.filter-input`, and the **Apply** button share the same minimum height (40px), font size (12px), and aligned control row presentation as the shared `.button` controls. Remove the smaller `.filter-apply` override (currently 36px and 10px) or replace it with the shared size. Keep the filter row layout responsive: desktop controls wrap cleanly without overflow, and the narrow two-column filter grid keeps the controls usable. Do not change filter query parameters, apply behavior, or loading/error state.
- Keep `.filter-select` width and layout behavior in each local context. Do not force a full-width inline select where a context already constrains width, and keep local classes such as `.role-select`, `.manager-controls select`, and `.assign-control select` working for their widths. Preserve the current custom chevron indicator without overlapping option text; keep the shared padding equal to the adjacent form-control text input as required by the existing select style rule.
- Treat `select[multiple]` (`#flight-batteries`) as a multi-select list control. Keep its existing multi-row height, padding, option list, and selection behavior unchanged. Do not apply the single-line height or chevron requirement to it.
- Keep all current functional behavior and accessibility: every select keeps its accessible name, label association, disabled state, option order, selected value, keyboard use, focus ring, and change behavior. Preserve form-control select matching with adjacent text inputs, including the airfield selects in Feature-T26, and verify the existing form-control select comparisons still pass.
- Update `frontend/SPEC.md` to state the consistent single-line select presentation and the equal Flights filter-row control size across the shared select controls. Do not add unrelated UI redesign rules.
- Prerequisites: None. This ticket does not depend on Feature-T27 or Feature-T28; those tickets may change detail dialogs, but the shared select CSS must remain valid for their selects too.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T17.md`
- `harness/tickets/done/Bug-T17.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`

The frontend source, style, and test paths are covered by the built-in `frontend/src/` allowance. The two listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `select-shared-presentation-browser`: add a browser check scenario (for example `ADMIN: consistent select controls`) in `frontend/tools/browser-check.mjs`. Hold the browser, 1280x900 desktop viewport, zoom, font assets, and focus state constant. Read computed style from a visible `.form-control` text input as the baseline (for example `#flight-duration` in the Add Flight modal, or another `.form-control` input on the same viewport). For each listed single-line select, assert the computed height/min-height (within 0.5px), font family, font size, font weight, line height, text color, background color, border widths/styles/colors, border radius, padding top/right/bottom/left, focus outline and focus border colors match the baseline; assert `appearance` is `none` and background-image is not `none` for every single-line select; assert the reference input has no select chevron background image. Cover all of these select surfaces:
  - `/flights` filter row: the four filter selects, two date inputs, and **Apply** button must share the same rendered height (40px within 0.5px) and font size (12px). Assert the row wraps without horizontal overflow and that Apply still sends the selected pilot/model/airfield/battery/date query values. Also check `#flight-export-format` against the adjacent Export flights button size and shared select presentation.
  - `/flights` import form: `#flight-import-mode` and `#flight-import-format` match the shared select presentation and still preview/import with unchanged values.
  - `/flights` Add Flight modal: `#flight-pilot`, `#flight-model`, `#flight-airfield`, and `#flight-connection-mode` keep the shared `.form-control` select presentation against `#flight-duration`; `#flight-batteries` remains a multi-row `select[multiple]` with its existing multi-select height and usable multi-option behavior, not a 40px single-line select.
  - `/data-transfer`: `#backup-mode` matches the shared select presentation and keeps its merge/replace options and disabled behavior.
  - `/users`: the role select, pilot manager select, and `#edit-role` match the shared select presentation; existing role-change, manager-assignment, and account-edit behavior remains unchanged.
  - `/models/:id` and `/pilots/:id`: `#model-status-quick`, the manager select, and the edit modal selects match the shared select presentation; existing status-change and edit behavior remains unchanged.
  - `/airfields`, `/airfields/:id`: create, edit, and share selects keep the Feature-T26 matching against adjacent text inputs with equal padding and no overflow.
- `select-narrow-layout-and-focus-browser`: in the same browser scenario, repeat the Flights filter-row measurement at a 390px narrow viewport. Assert each filter select, date input, and Apply button has the same shared height, remains inside the viewport, and the two-column layout has no document horizontal overflow. Tab through each filter select and assert the shared focus ring is visible and the select is keyboard operable. Assert selecting values and clicking Apply still refreshes the flights register with the same query parameters.
- `select-existing-behavior-regressions`: keep the existing browser scenarios passing, including `ADMIN: shared airfield create and edit`, `ADMIN: airfield-share-keyboard-grant-cancel-revoke`, `ADMIN: change account role`, `ADMIN: assign pilot manager`, `ADMIN: edit and delete account`, `ADMIN: shared airfield create and edit`, `ADMIN: preview JSON Merge and Replace`, `ADMIN: record a flight`, `PILOT: flight-editor-permission-and-refresh`, `PILOT: model create, edit, and status`, and the flight export/import blocked and saved-file scenarios. Their select option labels, values, disabled states, and request behavior must remain unchanged.
- `select-component-behavior-regression`: existing frontend component tests in `frontend/src/features/resources/ResourceListView.test.ts`, `frontend/src/features/users/UserManagementView.test.ts`, `frontend/src/features/dataTransfer/DataTransferView.test.ts`, `frontend/src/features/resources/modelPilotSharing.test.ts`, and `frontend/src/features/resources/modelTypeAndImage.test.ts` must continue to pass unchanged for filter, import, backup-mode, role, manager, and form-select behavior.
- `select-documentation-review`: review `frontend/SPEC.md` against the implemented select presentation and Flights filter-row layout. Verify no stale statement says the Flights filter selects are smaller than adjacent buttons or that only airfield selects use the shared presentation. Record the review evidence in the handoff.

Standard project checks:

- From `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The configured browser check uses the documented local environment (root `.env`, installed dependencies, and Chrome) and runs `node tools/browser-check.mjs`; it does not install packages. The `make browser-check-container` target builds an image and runs `npm ci`; do not use it unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- No backend, API annotation, OpenAPI generation, or frontend API type generation is required because no API contract changes.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`.
- Audit the final changed-path list. Only the declared implementation paths may change. Confirm no backend, API contract, generated type, dependency, list behavior, filter query, form submission, or unrelated file changed.

## One-time manual verification

None. The configured real-browser check covers computed select style, focus, filter-row geometry, narrow layout, and functional select behavior. If the required browser check cannot run in the environment, report the exact command and failure; do not claim visual verification.

## Acceptance criteria

1. Every single-line select control in the listed application views uses the shared select presentation: matching font, 12px size, 40px minimum height, text/background/border/radius/padding/focus ring, `appearance: none`, and the shared chevron indicator. The Flights filter selects match the adjacent date inputs and **Apply** button in height and font size. `select-shared-presentation-browser` verifies this.
2. Unclassed selects (`#flight-import-mode`, `#flight-import-format`, `#backup-mode`) and `.filter-select` controls across Flights, models, pilots, users, and data transfer match the same shared presentation without changing local width constraints. `select-shared-presentation-browser` verifies this.
3. The Flights filter row wraps cleanly with no horizontal overflow at desktop and 390px narrow widths, keeps the 40px/12px shared size, and keeps filter/apply query behavior unchanged. `select-narrow-layout-and-focus-browser` verifies this.
4. The multi-battery `select[multiple]` keeps its multi-row behavior, and all existing select option names, values, labels, disabled states, focus behavior, and form/filter/import/backup/role/manager actions remain unchanged. `select-existing-behavior-regressions` and `select-component-behavior-regression` verify this.
5. Airfield and all other `.form-control` selects keep matching adjacent text inputs with equal padding and the existing focus ring. `select-shared-presentation-browser` verifies this.
6. `frontend/SPEC.md` describes the shared select presentation and Flights filter sizing with no contradictory statements. Frontend typecheck, tests, production build, and the configured browser check pass.

## Optional: Specification changes

`frontend/SPEC.md` may change as described above. Keep other specification sections consistent and do not change backend or shared product rules that do not conflict with this UI fix.
