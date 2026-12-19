# Feature-T36. Improve battery register search and columns

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/SPEC.md",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryController.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryRepository.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryService.java",
    "backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java",
    "docs/SPEC.md",
    "docs/user-guide-content/admin.md",
    "docs/user-guide-content/pilot.md",
    "docs/user-guide-content/viewer.md",
    "frontend/SPEC.md",
    "frontend/src/api/schema.d.ts",
    "frontend/src/api/schema.test.ts",
    "frontend/src/api/types.ts",
    "frontend/src/features/resources/ResourceListView.test.ts",
    "frontend/src/features/resources/ResourceListView.vue",
    "frontend/src/services/flightlogApi.test.ts",
    "frontend/src/services/flightlogApi.ts",
    "frontend/tools/browser-check.mjs",
    "frontend/tools/user-guide.node-test.mjs"
  ],
  "checks": [
    {
      "cwd": "backend",
      "argv": ["./gradlew", "generateOpenApi"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "api:types"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "browser-check"]
    }
  ]
}
```

## Intent

The Batteries register has no way to narrow a long battery inventory. The owner requested a search and filter input in the Battery list display. The owner also asked to move the capacity out of the text below the battery name into its own column and to replace the plain HEALTH column text (`Good · 86 · Stable`) with an aligned status badge, the health score number, and a trend icon for improving, declining, or stable health. All authenticated roles read this register, so the search and the new cell presentation must work for `ADMIN`, `PILOT`, and `VIEWER` without changing permissions or mutations.

## Scope and contract

- This ticket changes the paginated `GET /api/batteries` list operation, the `/batteries` List register, and the related documentation and checks. It does not change other resource registers, the `/batteries` Health view, battery detail layout, battery creation, update, charge, retire, association, import, export, backup, or flight behavior.
- Add one optional query parameter `name` to `GET /api/batteries`. A missing, empty, or whitespace-only `name` applies no filter. Otherwise trim surrounding whitespace and keep batteries whose `name` contains the value as a case-insensitive substring. Apply the filter before pagination, preserve the existing list order for matching rows, and keep `page` and `size` validation, response shape, property set, authorization, and error statuses unchanged. `totalElements` and `totalPages` in `PageResponse<BatteryResponse>` must describe the filtered set. Every authenticated role receives the same filtered result. Do not add new response fields or other filter parameters.
- Update the OpenAPI annotations and regenerate the contract so `GET /api/batteries` documents `name` as an optional query string parameter next to `page` and `size`. Review the ignored `contracts/openapi.yaml`, regenerate the tracked `frontend/src/api/schema.d.ts` with `npm run api:types`, and commit only the tracked generated type change. Do not hand-edit generated files.
- In the `/batteries` List view, add one battery search form in the table toolbar: a `role="search"` container labeled `Search batteries`, a visible label `Search batteries` connected to a text input with placeholder `Battery name`, and a visible **Apply** button. The form appears only for the battery List view, not for other resource registers and not while the Health view is shown. Submitting the form by **Apply** or Enter trims the query, resets the page to `0`, and loads the register from the server with the `name` filter. An empty or whitespace-only query loads the unfiltered register. While the request is pending, keep the previous state rules and disable no unrelated controls; do not show stale rows from an older query after the newer query resolves. Show loading, error with retry, and filtered no-match states. When an active search returns no rows, show the distinct empty title `No batteries match this search` and do not show an unfiltered row. Keep the existing `Add battery` control and List/Health view control unchanged.
- Save the active search value in the route query as `name` together with `page`, and restore it when the battery List view loads from that query. Opening a battery detail from a filtered list and returning with the router Back action keeps the search value, the page query, and the filtered result. Do not add `name` to query strings for other resource registers.
- Add a `CAPACITY` column to the battery register after `CELLS` and before `LIFETIME CYCLES`. Its cell shows `${capacity} mAh` when capacity is present and `—` otherwise. Remove the capacity from the secondary text below the battery name, and keep the other secondary metadata (manufacturer, battery type, continuous discharge, charge rating, maximum discharge rating, purchase date, and weight) unchanged. Do not reorder other columns; `BATTERY`, `PILOTS`, `CELLS`, `CAPACITY`, `LIFETIME CYCLES`, `HEALTH`, `STATUS`, and the open-record column remain the complete order.
- Keep the `HEALTH` column after `LIFETIME CYCLES` and before `STATUS`. For a battery with a non-null score and a status other than `UNKNOWN`, render one structured cell with three aligned parts in this order: a status badge showing the humanized status (`Good`, `Fair`, or `Poor`), the integer health score as plain text, and a trend icon for `IMPROVING` (up), `DECLINING` (down), `STABLE` (stable), or `UNKNOWN` (neutral unknown indicator). Use the existing status-badge presentation and existing application text and background tokens; `GOOD` uses the normal badge, `FAIR` the warning badge, and `POOR` the danger badge. Do not introduce a new text color without checking contrast of at least 4.5:1 against its background surface. When health data is missing, the score is null, or the status is `UNKNOWN`, render the visible text `Unknown` instead of the badge, score, and trend parts. Do not rely on color alone: each trend icon must expose the exact accessible name `Trend: Improving`, `Trend: Declining`, `Trend: Stable`, or `Trend: Unknown`, and the score remains visible text. Keep the badge, score, and trend icon in stable sub-columns so they align across rows in the column.
- Keep the existing status column, detail links, pagination, page summary, sorting, and existing loading, error, and empty behavior for the unfiltered battery register. Do not change any other resource register rows, columns, filters, or health display.
- Update `backend/SPEC.md` for the new optional `name` query parameter and its trim and case-insensitive substring semantics. Update `docs/SPEC.md` and `frontend/SPEC.md` for the searchable battery register, the `CAPACITY` column, and the structured health cell, and remove contradictory statements that the health cell is a single `{Status} · {score} · {Trend}` text string. Update the role guides in `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md` so their health-column wording matches the badge, score, and trend icon and still explains `Unknown` and an unknown trend. Update guide assertions in `frontend/tools/user-guide.node-test.mjs` to match the revised wording. Do not document unrelated UI behavior.
- Prerequisites: None.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T36.md`
- `harness/tickets/done/Feature-T36.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/SPEC.md`
- `docs/SPEC.md`
- `docs/user-guide-content/admin.md`
- `docs/user-guide-content/pilot.md`
- `docs/user-guide-content/viewer.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`

The backend and frontend source, test, and style paths are covered by the built-in `backend/src/` and `frontend/src/` allowances. The listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `battery-list-filter-api`: add public HTTP tests in `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java`. Create batteries with distinct mixed-case names. Assert that `GET /api/batteries` without `name`, with `name=`, and with whitespace-only `name` return the same unfiltered page. Assert that a mixed-case substring returns only matching batteries, that surrounding whitespace is ignored, and that no match returns an empty page with `totalElements` `0` and `totalPages` `0`. Create enough matching batteries to span more than one page and assert page contents, `totalElements`, and `totalPages` for the filtered set. Assert that page and size validation still returns the existing `400` behavior and that unauthenticated callers receive `401`. Assert that response properties and required fields are unchanged.
- `battery-list-openapi-contract`: assert `GET /api/batteries` in `/v3/api-docs` documents the query parameters `page`, `size`, and `name`, with `name` in `query`, not required, and a string schema, and keeps the existing response and error schema references. In `frontend/src/api/schema.test.ts`, assert the generated `paths['/api/batteries']['get']['parameters']['query']` type and schema expose `name` as an optional string and keep `page` and `size`. In `frontend/src/services/flightlogApi.test.ts`, assert the battery list request encodes page, size, and a nonblank `name`, omits `name` when blank or omitted, and keeps existing callers that pass only a page working. Confirm that a repeat `npm run api:types` generation produces no further `frontend/src/api/schema.d.ts` diff.
- `battery-register-search-component`: in `frontend/src/features/resources/ResourceListView.test.ts`, verify the battery List view renders one `Search batteries` form and no search form appears for pilots, models, airfields, flights, or the battery Health view. Applying a padded name sends the trimmed value to the battery list request with page `0`, replaces the rows and page metadata with the response, saves `name` and `page` in the route query, and clearing the query reloads unfiltered results. Restoring a route with `name` and `page` loads the filtered register and fills the input. A no-match response shows `No batteries match this search` and no row. Pagination after a search keeps `name` in the request and route query. Keep retry and error behavior covered.
- `battery-register-columns-component`: in `frontend/src/features/resources/ResourceListView.test.ts`, assert the battery register header order includes `CAPACITY` between `CELLS` and `LIFETIME CYCLES`, that the capacity cell shows `2200 mAh` (and `—` when absent), and that the battery name secondary text no longer contains the capacity value while it still contains the manufacturer, type, C-ratings, purchase date, and weight metadata. Assert the existing battery metadata, pilot list, cycle count, status, and detail-link behavior still passes.
- `battery-register-health-cell-component`: in `frontend/src/features/resources/ResourceListView.test.ts`, replace the old `{Status} · {score} · {Trend}` assertions with durable assertions for `GOOD`, `FAIR`, `POOR`, unknown status, null score, missing health, and every trend value. For known health, assert the `.health-cell` contains the visible humanized status badge text, the exact integer score text, and a trend indicator with the exact accessible name `Trend: Improving`, `Trend: Declining`, `Trend: Stable`, or `Trend: Unknown`; for unknown health, assert visible `Unknown` and no score or trend parts. Assert `ADMIN`, `PILOT`, and `VIEWER` see the same structure. Assert the health cell does not rely on color alone because the score and accessible trend name are present and the marker is distinct.
- `battery-register-search-and-health-browser`: update `frontend/tools/browser-check.mjs` and the named real-browser scenarios `battery-health-admin`, `battery-health-pilot`, and `battery-health-viewer`. Before opening Health as each role, assert the battery register header order contains `CAPACITY` after `CELLS` and before `LIFETIME CYCLES`, that the capacity value is in the `CAPACITY` cell and not in the `BATTERY` cell, and that the health cell reads `Unknown` before any scored charge. After scoring charges, assert the health cell shows the aligned badge, score, and trend icon with the accessible name `Trend: Unknown` or `Trend: Improving` and the expected values, not the old single text string. Apply the synthetic battery name in the search input, verify the request is `GET /api/batteries` with `name` and `page=0`, and assert the register contains only matching rows and the filtered count. Open a matching detail row and return with Back; assert the search input, `name` query, and filtered row remain. Clear and apply the search and assert the unfiltered rows and pager return. Assert the search form is not present on another resource register. Update `battery-health-null-score` to use the same structured unknown/known health expectations. Keep the existing `List` and `Health` toggle, pagination, and guide capture scenarios passing; keep capture names and scenario names unchanged.
- `battery-register-documentation-review`: review `backend/SPEC.md`, `docs/SPEC.md`, `frontend/SPEC.md`, `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md` against the implemented behavior. Confirm the `name` parameter semantics, column order, capacity move, structured health cell, and unknown states are consistent and no stale statement still requires the old `{Status} · {score} · {Trend}` string. Run `frontend/tools/user-guide.node-test.mjs` through the configured Node test target after updating its assertions. Record the review evidence in the handoff.
- Retain these exact screenshot files under the active run folder's `evidence/` directory (replace `<run-id>` with that folder's actual ID) and cite each literal full path in the handoff; screenshots remain run evidence, not implementation-commit paths: `harness/runs/<run-id>/evidence/battery-register-desktop-1280x900.png` — ADMIN `/batteries` at 1280x900 after load showing search controls, the `CAPACITY` column, and a known health row with badge, score, and trend icon; `harness/runs/<run-id>/evidence/battery-register-search-filtered-1280x900.png` — ADMIN `/batteries` at 1280x900 after applying a synthetic battery name showing one matching row and the filtered count; `harness/runs/<run-id>/evidence/battery-register-mobile-390x844.png` — ADMIN `/batteries` at 390x844 showing the search controls and structured health cell without page-level horizontal overflow.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Backend API annotation changes: from `backend/`, run `./gradlew generateOpenApi` and review `contracts/openapi.yaml`; from `frontend/`, run `npm run api:types`, inspect the tracked `frontend/src/api/schema.d.ts` diff, and confirm a repeat generation is clean. Do not commit `contracts/openapi.yaml`.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`.
- Documentation review: inspect the named specification and guide files for stale health-column or capacity text, and inspect the three retained screenshots at their listed viewports and states. Confirm that the search controls, capacity column, structured health cells, and mobile layout render as described; record any mismatch with the screenshot path and failing element.

## One-time manual verification

None. The configured real-browser check verifies the search request, filtered rows, column values, health cell accessibility, and desktop and narrow geometry. If the browser check cannot run, report the exact command and failure; do not claim visual verification.

## Acceptance criteria

1. `GET /api/batteries` accepts optional `name`, trims surrounding whitespace, treats blank as unfiltered, matches battery names by case-insensitive substring before pagination, preserves the response contract and authorization, and reports filtered `totalElements` and `totalPages`. `battery-list-filter-api` verifies this.
2. The battery List view shows one `Search batteries` input and **Apply** control for every authenticated role, applies trimmed queries through the server, resets to page `0`, restores search and page from the route query, shows the distinct no-match state, and leaves other registers and the Health view without this form. `battery-register-search-component` and `battery-register-search-and-health-browser` verify this.
3. The battery register has a `CAPACITY` column after `CELLS` and before `LIFETIME CYCLES` with `${capacity} mAh`, and the secondary text below the name no longer repeats capacity while retaining the other metadata. `battery-register-columns-component` and `battery-register-search-and-health-browser` verify this.
4. The HEALTH column remains between `LIFETIME CYCLES` and `STATUS` and shows aligned status badge, integer score, and accessible trend icon for known health and visible `Unknown` for unknown health, without relying on color alone. `battery-register-health-cell-component`, `battery-register-search-and-health-browser`, and `battery-health-null-score` verify this.
5. Other resource registers, battery Health view, battery detail, mutations, API response shape, and existing pagination and guide capture behavior remain unchanged. Existing frontend, backend, and browser checks pass.
6. The listed specifications and role guides match the new API and register behavior with no contradictory statement, the three named screenshot files exist and are cited in the handoff, and backend tests, Checkstyle, OpenAPI generation, frontend typecheck, tests, production build, and the configured browser check pass.

## Optional: Specification changes

`backend/SPEC.md`, `docs/SPEC.md`, `frontend/SPEC.md`, `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md` may change as described above. Keep every other occurrence of battery register, health column, and list-filter rules consistent and do not change unrelated product rules.
