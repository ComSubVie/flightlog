# Feature-T59. Add saved register and statistics views

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/SPEC.md",
    "backend/src/main/java/com/flightlog/backend/savedview/SavedView.java",
    "backend/src/main/java/com/flightlog/backend/savedview/SavedViewController.java",
    "backend/src/main/java/com/flightlog/backend/savedview/SavedViewFilters.java",
    "backend/src/main/java/com/flightlog/backend/savedview/SavedViewKind.java",
    "backend/src/main/java/com/flightlog/backend/savedview/SavedViewRepository.java",
    "backend/src/main/java/com/flightlog/backend/savedview/SavedViewRequest.java",
    "backend/src/main/java/com/flightlog/backend/savedview/SavedViewResponse.java",
    "backend/src/main/java/com/flightlog/backend/savedview/SavedViewService.java",
    "backend/src/main/resources/db/migration/V14__add_saved_views.sql",
    "backend/src/test/java/com/flightlog/backend/DatabaseMigrationTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java",
    "backend/src/test/java/com/flightlog/backend/SavedViewApiTest.java",
    "docs/SPEC.md",
    "docs/architecture.md",
    "frontend/SPEC.md",
    "frontend/src/api/schema.d.ts",
    "frontend/src/api/schema.test.ts",
    "frontend/src/api/types.ts",
    "frontend/src/features/resources/ResourceListView.test.ts",
    "frontend/src/features/resources/ResourceListView.vue",
    "frontend/src/features/savedViews/SavedViewsControl.test.ts",
    "frontend/src/features/savedViews/SavedViewsControl.vue",
    "frontend/src/features/savedViews/savedViews.test.ts",
    "frontend/src/features/savedViews/savedViews.ts",
    "frontend/src/features/statistics/StatisticsView.test.ts",
    "frontend/src/features/statistics/StatisticsView.vue",
    "frontend/src/services/flightlogApi.test.ts",
    "frontend/src/services/flightlogApi.ts",
    "frontend/src/style.css",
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

Users can filter and sort registers and statistics, but FlightLog does not remember a named filter set or let a user restore one. Add private per-user saved views for the Pilots, Models, Airfields, Flights, Batteries, and Statistics views. A saved view stores the active filters and sort values for one view, not the current page. A user can create, apply, and delete their own saved views from the matching view.

### Source

Source: reported missing features in the handoff from another session: "**Saved filters/views** and a **flight calendar view**." and the owner note that the calendar view is already implemented by Feature-T56; baseline revision `3ea11af280480b7433636a11cab71e3597b5ad24` captured immediately before authoring this ticket.

## Scope and contract

- Owner decision, 2026-12-30: the owner approved the proposed defaults, including server-side private saved views for the register filters and statistics filters, saving filters and sort but not page number. This ticket covers only saved views. Register search, global search, user preferences, theme, timezone, calendar, and flight statistics calculations are separate tickets.
- Add one new table through `backend/src/main/resources/db/migration/V14__add_saved_views.sql` for saved views owned by one user account. Each row stores the owner, one `SavedViewKind`, the trimmed name, and the saved filter object, with an ID, version, and transfer key. The table must have a unique transfer key and a foreign key to `users(id)` with `on delete cascade`, so deleting an account or a backup Replace that deletes users also removes that user's saved views without an orphan row. V14 follows Feature-T61's V12 and Feature-T63's V13; Feature-T60 uses V15. Do not renumber or edit an applied migration. Saved views are not part of the version-1 backup document, and backup export and import schemas remain unchanged.
- `SavedViewKind` has exactly `PILOTS`, `MODELS`, `AIRFIELDS`, `FLIGHTS`, `BATTERIES`, and `STATISTICS`. One saved view belongs to one authenticated user and is visible only to that user. Every authenticated role can create, list, apply, and delete only its own saved views. There is no sharing, role-based sharing, or cross-user read.
- `GET /api/saved-views` returns one paginated `PageResponse<SavedViewResponse>` for the authenticated user. It has optional query parameter `kind` (`type: string`, `required: false`, exact values `PILOTS`, `MODELS`, `AIRFIELDS`, `FLIGHTS`, `BATTERIES`, `STATISTICS`) plus the standard `page` and `size` parameters, in the order `kind`, `page`, `size`. Missing, empty, or whitespace-only `kind` applies no filter. Any other nonblank value returns `400` with message `Request could not be parsed` and empty field errors. Invalid `page` or `size` returns the existing standard `400`. The response includes only the caller's saved views, ordered by kind in enum declaration order, then name case-insensitive ascending, then ID ascending. `totalElements` and `totalPages` describe the matching saved views. The operation uses tag `Saved views`, operation ID `listSavedViews`, summary `List my saved views`, and a description that states private ownership, the `kind` filter, order, and read-only behavior. It documents exactly `200` with `PageResponseSavedViewResponse`, `400` and `401` with `ApiErrorResponse`, and no `403`, `404`, or `409`.
- `POST /api/saved-views` creates one saved view for the authenticated user and returns `201` with `SavedViewResponse`. The request is `SavedViewRequest` with exactly required `kind`, `name`, and `filters` properties. `kind` must be one of the six enum values. `name` is trimmed before validation and storage, must be nonblank, and must contain at most 80 characters after trimming; blank text returns `400` with message `Name must not be blank` and field error `name`, and overlong text returns `400` with message `Name must be 80 characters or fewer` and field error `name`. `filters` is a required JSON object whose keys are exact case-sensitive filter keys and whose values are strings. Unknown keys return `400` with message `Unsupported filter key` and field error `filters` naming the key; null or non-string values return `400` with message `Filter values must be strings` and field error `filters`. Trim every value and omit entries that are blank after trimming; an empty `filters` object is valid. Do not validate the stored string values against the target list or statistics endpoints; the target endpoint validates them when the view is applied. The allowed keys per kind are: `PILOTS` allows `search`, `sort`, `order`; `MODELS` allows `name`, `type`, `status`, `minSizeMm`, `maxSizeMm`, `minWeightGrams`, `maxWeightGrams`, `sort`, `order`; `AIRFIELDS` allows `search`, `sort`, `order`; `FLIGHTS` allows `search`, `pilotId`, `modelId`, `airfieldId`, `batteryId`, `fromDate`, `toDate`, `sort`, `order`; `BATTERIES` allows `name`, `sort`, `order`; `STATISTICS` allows `pilotId`, `modelId`, `airfieldId`, `batteryId`, `fromDate`, `toDate`. No kind allows `page`, `size`, `view`, `create`, `copyFrom`, or any other key. Duplicate names for the same user and kind are compared case-insensitively after trimming and return `409` with message `A saved view with this name already exists`; the same name for another kind or another user is allowed. The operation uses tag `Saved views`, operation ID `createSavedView`, summary `Create a saved view`, and a description that states private ownership, validation, and no audit entry. It documents exactly `201` with `SavedViewResponse`, `400` with `ApiErrorResponse`, `401` with `ApiErrorResponse`, and `409` with `ApiErrorResponse`, and no `403` or `404`.
- `DELETE /api/saved-views/{id}` deletes one saved view owned by the authenticated user and returns bodyless `204`. A missing view and a view owned by another user both return `404` with `ApiErrorResponse`, without disclosing the owner. A non-numeric path text returns the standard `400` parse error, unauthenticated calls return `401`, and no `403` or `409` is documented. The operation uses tag `Saved views`, operation ID `deleteSavedView`, summary `Delete a saved view`, and a description that states private ownership and no audit entry.
- Use manual `@ApiResponses` annotations for the delete operation so only `204`, `400`, `401`, and `404` are documented; do not use the shared no-content annotation that adds `403`. Saved-view create and delete write no audit entry. The create, list, and delete operations never modify flights, pilots, models, airfields, batteries, statistics, or any other row.
- `SavedViewResponse` has exactly the required non-null properties `id` (`integer`, `format: int64`), `kind` (`SavedViewKind`), `name` (`string`), and `filters` (object with string additional properties). `SavedViewRequest` has exactly required `kind`, `name`, and `filters`; its generated `name` schema has `type: string`, `minLength: 1`, and `maxLength: 80`, and its generated `filters` schema is an object with string additional properties. Give these exact property descriptions: `id` `Numeric identifier of this saved view.`; `kind` `View type this saved filter set applies to.`; `name` `Trimmed saved-view name.`; `filters` `Object mapping view-specific filter keys to trimmed nonblank string values; blank values are omitted.` for the response and `Object mapping allowed view-specific filter keys to string values; keys must be supported by the selected kind, values are trimmed and blank values are omitted, and unknown keys or non-string values return 400.` for the request. Ensure every response schema requires its complete property set. Regenerate the ignored `contracts/openapi.yaml` with `./gradlew generateOpenApi`, review it, regenerate the tracked `frontend/src/api/schema.d.ts` with `npm run api:types`, review the diff, and confirm a repeat run leaves it unchanged. Do not hand-edit generated files.
- Frontend API and types: add `SavedViewKind`, `SavedViewResponse`, `SavedViewRequest`, and `SavedViewListQuery` aliases in `frontend/src/api/types.ts`; add `flightlogApi.savedViews.list(kind, page, size)` issuing `GET /api/saved-views` with exact query keys `kind`, `page`, and `size`, `flightlogApi.savedViews.create(data)` issuing `POST /api/saved-views`, and `flightlogApi.savedViews.remove(id)` issuing `DELETE /api/saved-views/{id}`. Omit `kind` when blank. Use the generated request and response types.
- Add `frontend/src/features/savedViews/SavedViewsControl.vue` and helpers in `frontend/src/features/savedViews/savedViews.ts`. Add one control to each supported view: the Pilots, Models, Airfields, Flights, and Batteries register toolbars, and the Statistics filter area. Hide the control in the battery Health view and while the airfield Map view is active; keep the complete airfield map overview unchanged. The control has one `role="group"` labeled `Saved views`, a visible label `Saved views` connected to a select with `id="saved-view-select"`, an option `Choose a saved view` plus one option for each saved view for the current kind sorted by name case-insensitive ascending then ID ascending, a button `Apply view`, a button `Delete view`, a visible label `View name` connected to input `id="saved-view-name"`, and a button `Save view`. Use only existing shared classes and palette values; add any new layout rules to `frontend/src/style.css` and do not introduce a new text color pair.
- Saved views load through the API and all pages are read with the existing `fetchAllPages` helper. Cache loaded saved views by authenticated user ID and kind so a route-query remount of a register does not send another saved-view list request; update the cache after create and delete and do not cache a failed load. While loading show `Loading saved views…`. On load failure show the server message with a `Retry` button; keep the save action usable and disable apply and delete until views load. Clicking `Save view` with a blank name shows `View name is required.` with a `role="alert"` message and sends no request. Saving sends one `POST /api/saved-views` with the current kind, the trimmed name, and only the active applied route-query filter and sort keys allowed for that kind, with blank values omitted and `page`, `size`, `view`, `create`, `copyFrom`, and unrelated keys excluded. Read the active route query, not unapplied form edits. On save success, show `View saved.` in a `role="status"` message, clear the name input, add and select the returned view, and return focus to the `Save view` button. On save failure, keep the name and selection unchanged, show the server message in a `role="alert"` message, and keep focus on `Save view`. While a save is pending, disable only `Save view`.
- `Apply view` is disabled when no view is selected. Activating it replaces the route query with only the selected view's saved filter keys and values, resetting the register or statistics page to `0` and clearing other route keys; it issues no saved-view API request and the target register or statistics endpoint validates the applied values. Keep the selected view selected after apply. `Delete view` is disabled when no view is selected. It sends one `DELETE /api/saved-views/{id}`; on success remove the option, clear the selection, show `View deleted.` in a `role="status"` message, and move focus to the saved-view select; on failure keep the list and selection, show the server message in a `role="alert"` message, and move focus back to `Delete view`. While a delete is pending, disable only `Delete view`. Keep all controls keyboard reachable with visible focus and no page-level horizontal overflow at 1280 by 900 and 390 by 844 pixels. Apply works for every authenticated role.
- Applying a view on a register updates the route query and lets the existing register route restore the controls and load the filtered set once; applying a view on Statistics updates the route query and lets its existing route-query watcher load statistics once. Do not add saved-view state to the URL query beyond the existing filter keys. Do not change filtering, sorting, paging, detail navigation, or statistics calculation behavior.
- Update `docs/SPEC.md` with the private saved-view definition, kinds, stored filters, apply and delete behavior, cascade behavior, and backup exclusion. Update `backend/SPEC.md` with the endpoints, schemas, validation, statuses, order, paging, and migration rule. Update `frontend/SPEC.md` with the control, states, focus behavior, cache, query replacement, and hidden views. Update `docs/architecture.md` with the saved-view controller, service, repository, table, frontend control, and helper so existing architecture statements stay true. Keep guide content and capture definitions unchanged. Prerequisites: Feature-T57 must be complete so the active `search` keys exist and saved views accept them. Feature-T61 must merge its V12 migration and Feature-T63 must merge its V13 migration before this ticket adds V14, and Feature-T60 must follow this ticket with V15.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T59.md`
- `harness/tickets/done/Feature-T59.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/SPEC.md`
- `docs/SPEC.md`
- `docs/architecture.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`

The backend and frontend source, test, migration, and style paths are covered by the built-in `backend/src/` and `frontend/src/` allowances. `frontend/tools/user-guide.node-test.mjs` is listed so any existing guide capture or helper assertion affected by the new layout can be updated inside this ticket. The listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `saved-view-api` in `backend/src/test/java/com/flightlog/backend/SavedViewApiTest.java`: create saved views for two users and several kinds with mixed-case names and filter values. Assert `GET /api/saved-views` returns only the caller's views, accepts a missing, blank, or whitespace-only `kind` as unfiltered, filters by each valid `kind`, preserves the exact order and pagination metadata, validates `page` and `size`, and returns `400` for invalid `kind` and `401` for unauthenticated calls. Assert `POST /api/saved-views` trims the name and filter values, omits blank values, accepts an empty filter object, accepts every allowed key per kind, rejects every unknown key including `page`, `size`, `view`, `create`, and `copyFrom` with the specified `400`, rejects a blank or overlong name with the specified field error, rejects null or non-string filter values, rejects duplicate names for the same user and kind case-insensitively with `409`, allows the same name for another kind or user, and returns the exact `SavedViewResponse` schema. Assert `DELETE /api/saved-views/{id}` removes only the caller's view, returns `204` for its owner, `404` for a missing view or another user's view without disclosing ownership, `400` for invalid path text, and `401` for unauthenticated callers. Assert no optimistic behavior, no audit entry, and no change to business rows. Assert deleting a user removes that user's saved views through the database cascade.
- `saved-view-contract-and-migration` in `backend/src/test/java/com/flightlog/backend/SavedViewApiTest.java`, `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java`, `backend/src/test/java/com/flightlog/backend/DatabaseMigrationTest.java`, and `frontend/src/api/schema.test.ts`: assert the exact operation IDs, tags, summaries, descriptions, parameters, response schemas, `required` sets, enums, `name` bounds, `filters` object shape, status sets, and the absence of `403` on delete; add `GET /api/saved-views`, `POST /api/saved-views`, and `DELETE /api/saved-views/{id}` to the protected-operation inventory and add `/api/saved-views` to the complete paged-path inventory; update `DatabaseMigrationTest` for V14 and its latest-version and migration-count assertions, and assert the new table has a cascade foreign key and unique constraints. In `frontend/src/api/schema.test.ts`, assert the generated operation, query, request, and response types and the exact schema property sets. In `frontend/src/services/flightlogApi.test.ts`, assert `savedViews.list`, `savedViews.create`, and `savedViews.remove` encode the exact routes, query keys, bodies, and generated types. Confirm a repeat `npm run api:types` generation leaves `frontend/src/api/schema.d.ts` unchanged.
- `saved-view-component` in `frontend/src/features/savedViews/savedViews.test.ts`, `frontend/src/features/savedViews/SavedViewsControl.test.ts`, `frontend/src/features/resources/ResourceListView.test.ts`, and `frontend/src/features/statistics/StatisticsView.test.ts`: assert the helper selects only allowed active filter and sort keys per kind, trims and drops blank values, excludes page and unrelated keys, maps route resources to the correct kinds, and applies only saved filters. Assert the control renders the exact group, labels, select, buttons, and name input; loads all pages for one kind; uses the user-and-kind cache and does not send another saved-view list request on route-query remount; shows the loading, load-error with retry, blank-name validation, save success and failure, delete success and failure, pending button disable, status and alert messages, focus end states, selection, and sorting behavior; sends no mutation request for apply; sends one exact create and one exact delete request with the expected body or ID; and keeps the control hidden in battery Health and airfield Map views. Assert applying a saved view on a register replaces the route query and loads the register once with the saved filters and page reset, and applying a saved view on Statistics replaces its query and loads statistics once. Assert no page-level horizontal overflow at desktop and narrow geometries and keyboard reachability. Keep every existing component test passing.
- `saved-view-browser` in `frontend/tools/browser-check.mjs`: add the ADMIN scenario `saved-views-admin` that signs in, applies a register filter and sort, enters a view name and activates `Save view`, asserts one exact `POST /api/saved-views` request and the new option, clears the filters, selects the view and activates `Apply view`, asserts the route query and list request use the saved filter values and page `0`, navigates to Statistics, saves and applies a statistics view, deletes a view and asserts one `DELETE /api/saved-views/{id}` request and option removal, and asserts one saved-view list request per kind without duplicate remount loads. Keep every existing browser scenario and guide capture passing. Retain these exact screenshot files under the active run folder's `evidence/` directory and cite each literal full path in the handoff; screenshots remain run evidence, not implementation-commit paths: `harness/runs/<run-id>/evidence/saved-views-register-1280x900.png` — ADMIN register at 1280x900 with the saved-view control, selected view, and filtered rows; `harness/runs/<run-id>/evidence/saved-views-statistics-1280x900.png` — ADMIN `/statistics` at 1280x900 with the saved-view control and applied statistics view; `harness/runs/<run-id>/evidence/saved-views-narrow-390x844.png` — ADMIN register or statistics view at 390x844 showing the saved-view control without page-level horizontal overflow. An Evaluator fresh check rerun writes its own per-pass directory such as `evidence/evaluator-1/` instead of the shared folder.
- `saved-view-documentation-review`: update `backend/SPEC.md`, `docs/SPEC.md`, `frontend/SPEC.md`, and `docs/architecture.md` as described in Scope and contract. Verify the private ownership, kinds, allowed keys, validation, statuses, paging and ordering, cascade, backup exclusion, cache, query replacement, focus states, and hidden views are consistent. Keep guide content and capture definitions unchanged. Record the exact search commands and results in the handoff. Update `frontend/tools/user-guide.node-test.mjs` only if an existing helper or capture assertion requires it; keep the capture inventory unchanged.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Backend API annotation changes and generated contract: from `backend/`, run `./gradlew generateOpenApi` and review the ignored `contracts/openapi.yaml`; do not commit it. Run this before the frontend tests because `frontend/src/api/schema.test.ts` reads that generated contract. From `frontend/`, run `npm run api:types`, review the tracked `frontend/src/api/schema.d.ts` diff, and confirm a repeat run leaves it unchanged.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- Migration checks: from `backend/`, run `./gradlew test` including `DatabaseMigrationTest`, and confirm the new migration applies on a fresh database and preserves existing rows. Do not edit an applied migration.
- Profile checks: the execution profile lists `./gradlew generateOpenApi`, `npm run api:types`, and `npm run browser-check`; the runner adds the automatic backend test/Checkstyle and frontend typecheck/test/build checks. Confirm every changed path stays inside the execution profile paths.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`. The Evaluator reruns read-only Prettier check mode with `frontend/node_modules/.bin/prettier --check <exact Markdown paths>` from the repository root; the tool-managed runner's `format-markdown` log provides the write-mode evidence.

## One-time manual verification

None. Backend tests, component tests with the real router, and the configured browser check verify private ownership, validation, pagination, applying, deleting, request counts, focus states, and desktop and narrow layouts. If the browser check cannot run, report the exact command and failure; do not claim visual verification.

## Acceptance criteria

1. The new saved-view persistence stores one private named filter set per user and kind, cascades on user deletion, preserves existing tables and data, and stays outside the version-1 backup contract. `saved-view-api` and `saved-view-contract-and-migration` verify this.
2. `GET /api/saved-views`, `POST /api/saved-views`, and `DELETE /api/saved-views/{id}` implement the specified ownership, paging, ordering, validation, duplicate conflict, status, schema, and no-audit behavior, and generated OpenAPI and frontend types match with a clean repeat generation. `saved-view-api` and `saved-view-contract-and-migration` verify this.
3. Each supported register and Statistics shows the saved-view control with save, apply, delete, loading, error, status, focus, and hidden-view behavior; saved views load once per user and kind without duplicate remount requests; applying a view resets the page and replaces the route query and loads the target view once. `saved-view-component` and `saved-view-browser` verify this.
4. The listed specifications and architecture agree with the implemented behavior, the listed screenshot files exist and are cited, and backend tests, Checkstyle, OpenAPI generation, frontend typecheck, tests, production build, and the configured browser check pass; unrelated behavior remains unchanged.

## Optional: Specification changes

`backend/SPEC.md`, `docs/SPEC.md`, `frontend/SPEC.md`, and `docs/architecture.md` may change only for saved views, the saved-view table and migration, the endpoints and schemas, the frontend control, cache, query replacement, and hidden views. Do not change unrelated product behavior, register filters, sorting, statistics calculations, calendar, search, or existing route statements.
