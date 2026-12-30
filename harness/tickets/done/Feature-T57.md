# Feature-T57. Add text search to pilot, airfield, and flight registers

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/SPEC.md",
    "backend/src/main/java/com/flightlog/backend/airfield/AirfieldController.java",
    "backend/src/main/java/com/flightlog/backend/airfield/AirfieldService.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightListParameters.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightService.java",
    "backend/src/main/java/com/flightlog/backend/pilot/PilotController.java",
    "backend/src/main/java/com/flightlog/backend/pilot/PilotService.java",
    "backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java",
    "backend/src/test/java/com/flightlog/backend/PilotModelFlightSummaryApiTest.java",
    "backend/src/test/java/com/flightlog/backend/PilotModelSortingApiTest.java",
    "backend/src/test/java/com/flightlog/backend/RegisterSearchApiTest.java",
    "backend/src/test/java/com/flightlog/backend/RegisterSortingApiTest.java",
    "docs/SPEC.md",
    "frontend/SPEC.md",
    "frontend/src/api/schema.d.ts",
    "frontend/src/api/schema.test.ts",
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

The Models and Batteries registers have text search forms, but the Pilots, Airfields, and Flights registers have no text search. Pilots and airfields can only be paged or sorted, and flights can only be filtered by record IDs and dates. A pilot cannot find a record by a name or text value in these registers. Add one optional server-side text search to each of these three list endpoints and add one labeled search control to each corresponding register for every authenticated role.

### Source

Source: reported missing features in the handoff from another session: "**Search is partial.** Only models and batteries have a search form. Pilots, airfields, and flights (beyond filters) have no text search, and there is no global search."; baseline revision `f9086dd48737d69b3374f34946760fac1437f05b` captured immediately before authoring this ticket.

## Scope and contract

- Owner decision, 2026-12-30: the owner approved the proposed defaults, including this ticket's register search fields, and asked the Ticket Author to author separate tickets for register search, global search, saved views, and user preferences. This ticket covers only register text search on Pilots, Airfields, and Flights. Global search, saved views, user preferences, and UTC or timezone changes are separate tickets.
- Owner decision, 2026-12-30, refinement: the owner resolved the open decision in `harness/runs/Feature-T57-20261230-1430/human-acceptance.md`. Part B row 1 records decision `A`, the option "Refine the ticket to add `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java` to `Execution profile.paths` and update the test expectation for `search`", and Part D marks "Decisions given, continue." The human record states the human `Markus Schabel` and the date/time `20261230-1536 CET`. The owner wrote in chat: "Decisions given, please continue. In case it is necessary I also authorize any WIP checkpoints." This refinement adds that exact test path to `Execution profile.paths`, because it sits under the built-in `backend/src/` scope and needs no new allowance, and requires the `register-search-openapi-contract` check to update only its exact `GET /api/flights` query-parameter inventory for the new `search` parameter. Every other requirement, acceptance criterion, field list, UI requirement, allowance, check, and excluded endpoint stays unchanged.
- `GET /api/pilots` adds one optional query parameter `search` (`type: string`, `required: false`, no `format`, no `allowableValues`, no pattern). Missing, empty, or whitespace-only `search` applies no filter. Otherwise trim surrounding whitespace and match a pilot when any non-null field among `name`, `description`, and `registration` contains the trimmed value as a case-insensitive substring using the existing model-search semantics. Apply `search` before pilot sorting and pagination. `sort` and `order` keep their existing validation, values, tie breaks, and error messages. `totalElements` and `totalPages` describe the filtered pilot set. Without `sort`, matching pilots keep the existing default order. No match returns an empty page with `totalElements: 0` and `totalPages: 0`. Every authenticated role receives the same filtered pilots. Response fields, authorization, status codes, and read-only behavior remain unchanged.
- `GET /api/airfields` adds one optional query parameter `search` with the same blank, trim, and case-insensitive substring rules. Match an airfield when its non-null `name` or `madbId` contains the trimmed value. Apply `search` after the existing role visibility and `pilotId` rules and before airfield sorting and pagination. `search` never grants access to a private, unowned, or unshared airfield. An unknown or unmanaged `pilotId` keeps its existing visibility behavior, and a matching airfield the caller cannot read is absent from the response. Sorting, `pilotId`, `totalElements`, and `totalPages` keep their existing semantics for the filtered visible set. Every authenticated role receives the same permitted filtered airfields. Response fields, visibility, authorization, status codes, and read-only behavior remain unchanged.
- `GET /api/flights` adds one optional query parameter `search` with the same blank, trim, and case-insensitive substring rules. Match a flight when any of these values contains the trimmed value: `event`, `weather`, the flight's pilot name, the flight's model name, the name of its airfield only when the caller can read that airfield, and the name of any battery associated with the flight. A hidden airfield name must never match or be revealed by the search. Combine `search` with the existing pilot, model, airfield, battery, and UTC `fromDate`/`toDate` filters with logical AND. Apply `search` before flight sorting and pagination. An inaccessible `airfieldId` filter still returns the same empty page as an unknown ID, and `fromDate` after `toDate` still returns `400` with `fromDate must not be after toDate`. Sorting, ties, default order, `totalElements`, `totalPages`, response redaction, and role parity keep their existing semantics for the filtered set. Response fields, authorization, status codes, and read-only behavior remain unchanged.
- Update the OpenAPI parameter declarations for `GET /api/pilots`, `GET /api/airfields`, and `GET /api/flights`. Document `search` as an optional query string with a nonblank description that states the trimmed case-insensitive substring rule, the matched fields, and the blank no-filter semantics. Keep these exact parameter orders: pilots `page`, `size`, `search`, `sort`, `order`; airfields `page`, `size`, `pilotId`, `search`, `sort`, `order`; flights `pilotId`, `modelId`, `airfieldId`, `batteryId`, `search`, `fromDate`, `toDate`, `page`, `size`, `sort`, `order`. Regenerate the ignored `contracts/openapi.yaml` with `./gradlew generateOpenApi`, review it, regenerate the tracked `frontend/src/api/schema.d.ts` with `npm run api:types`, and confirm a repeat generation leaves it unchanged. Do not hand-edit generated files. Do not change any response schema.
- Pilots register UI in `frontend/src/features/resources/ResourceListView.vue`: add one `role="search"` form labeled `Search pilots` with a visible label `Search pilots` connected to a text input with `id="pilot-search-input"` and placeholder `Name, registration, or description`, and one visible **Apply** submit button. The form appears only for the pilots register. Submitting by **Apply** or Enter trims the value, resets the page to `0`, sends the trimmed nonblank value as `search` to `GET /api/pilots`, and clears the query when blank. Save the active value in the route query as `search` together with `page` and any active `sort` and `order`, and restore it into the input and request on load. Paging, sorting, and detail Back navigation keep `search`. Keep existing loading, error with retry, and stale-response behavior; a failed request keeps the entered value and retries the same value. When a nonblank active search returns no rows, show the distinct empty title `No pilots match this search` and no unfiltered row; an unfiltered empty response keeps `No pilots yet`. Keep all existing pilot columns, images, sort controls, links, and role behavior unchanged.
- Airfields register UI: add one `role="search"` form labeled `Search airfields` with a visible label `Search airfields` connected to a text input with `id="airfield-search-input"` and placeholder `Airfield name or MA-DB ID`, and one visible **Apply** submit button. Show this form only in the airfield List view; keep it hidden while the Map view is active, and keep the complete airfield map overview unchanged. Submitting trims the value, resets the page to `0`, sends the trimmed nonblank value as `search` to `GET /api/airfields`, and clears the query when blank. Save and restore `search` in the route query with `page`, `sort`, `order`, and the existing `view=map` handling. Paging, sorting, and detail Back navigation keep `search`. Keep the existing visibility rules, loading, error with retry, stale-response, and empty behavior; a nonblank active search with no rows shows `No airfields match this search`; an unfiltered empty response keeps `No airfields yet`.
- Flights register UI: convert the existing flight filter container into one `role="search"` form labeled `Filter flights` with a submit action, keep all six existing filters and their accessible names, and add one labeled text input with `aria-label="Search flights"` and placeholder `Event, weather, pilot, model, airfield, or battery` before the **Apply** submit button. Submitting by **Apply** or Enter trims the value, resets the page to `0`, sends nonblank filters with the trimmed `search` to `GET /api/flights`, and omits blank values. Save and restore `search` in the route query with the existing `pilotId`, `modelId`, `airfieldId`, `batteryId`, `fromDate`, `toDate`, `page`, `sort`, and `order` keys. Paging, sorting, and detail Back navigation keep `search`. Keep the existing loading, error with retry, stale-response, date validation display, and inaccessible-airfield empty behavior; a nonblank active search with no rows shows `No flights match this search`, while an unfiltered or non-search empty response keeps the existing title. Keep the copy-flight, Add flight, sort, and all other flight controls unchanged.
- Do not add `search` to the Models or Batteries register forms, to `GET /api/flight-statistics`, `GET /api/flight-days`, flight export, flight import, flight references, backup, or any mutation operation. Do not change any response property, requiredness, nullability, or redaction. Do not change the airfield Map view, battery Health view, or any shared layout.
- Update `backend/SPEC.md` for the three new optional `search` parameters and their field lists, trim, case-insensitive substring, filter-order, sorting, pagination, visibility, and hidden-airfield rules. Update `docs/SPEC.md` and `frontend/SPEC.md` for the new searchable registers, controls, query keys, empty titles, and unchanged excluded views. Use the existing palette and typography without introducing a new text color pair. Keep every other register's filter and sort rules true. Prerequisites: None. Owner implementation order (2026-12-30): this ticket runs first, before Feature-T58, Feature-T61, Feature-T62, Feature-T63, Feature-T59, and Feature-T60.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T57.md`
- `harness/tickets/done/Feature-T57.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/SPEC.md`
- `docs/SPEC.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`

The backend and frontend source and test paths are covered by the built-in `backend/src/` and `frontend/src/` allowances. `frontend/tools/user-guide.node-test.mjs` is listed so any existing guide capture or helper assertion that the new layout requires can be updated inside this ticket. The listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `register-search-api` in `backend/src/test/java/com/flightlog/backend/RegisterSearchApiTest.java`: create pilots, airfields, batteries, models, and flights with distinct mixed-case text and one unreadable private airfield. Assert `GET /api/pilots` with no `search`, blank `search`, and whitespace-only `search` returns the same unfiltered page; a mixed-case substring in `name`, `description`, or `registration` matches the expected pilot; surrounding whitespace is ignored; no match returns an empty page with `totalElements: 0` and `totalPages: 0`; filtered results paginate and sort correctly with exact `totalElements` and `totalPages`; and `ADMIN`, `PILOT`, and `VIEWER` receive the same filtered result. Repeat equivalent assertions for `GET /api/airfields` with `name` and `madbId` matches, combined `pilotId` and role visibility, and proof that a private or unshared airfield name match is never returned to a caller who cannot read it. Repeat equivalent assertions for `GET /api/flights` with `event`, `weather`, pilot name, model name, readable airfield name, and battery name matches; prove that an unreadable private airfield name never matches, that `search` combines with `pilotId`, `modelId`, `airfieldId`, `batteryId`, and UTC date filters by AND, that an inaccessible airfield filter still returns an empty page, and that `search` does not change redaction or response fields. Assert the call writes no row or audit entry, and assert unauthenticated requests still return `401`.
- `register-search-openapi-contract` in `backend/src/test/java/com/flightlog/backend/RegisterSearchApiTest.java`, `backend/src/test/java/com/flightlog/backend/PilotModelFlightSummaryApiTest.java`, `backend/src/test/java/com/flightlog/backend/PilotModelSortingApiTest.java`, `backend/src/test/java/com/flightlog/backend/RegisterSortingApiTest.java`, `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java`, and `frontend/src/api/schema.test.ts`: assert each operation documents `search` as an optional query parameter with a string schema, no format, no enum, and a description that names the matched fields and the blank rule; update the exact parameter order and generated query-type expectations for all three operations; in `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java`, update the exact `GET /api/flights` OpenAPI query-parameter inventory in `flightListOpenApiDocumentsExactlyTheOptionalQueryParameters` — the exact parameter-name set and the name-to-(type, format) map — to include the new `search` parameter with type `string` and no format, while keeping every other parameter validation, response schema, and status inventory assertion unchanged. In `frontend/src/services/flightlogApi.test.ts`, assert pilots, airfields, and flights list calls trim a nonblank `search`, omit a blank `search`, and keep existing callers and sort encoding unchanged. Confirm a repeat `npm run api:types` generation leaves `frontend/src/api/schema.d.ts` unchanged.
- `register-search-component` in `frontend/src/features/resources/ResourceListView.test.ts`: mount the real register view for pilots, airfields, and flights with both roles. Assert the exact search form labels, input ids or accessible names, placeholders, and **Apply** controls exist only on their named registers; the airfield form is hidden while the Map view is active; the battery and model forms keep their existing behavior. Apply a padded search and assert one request with the trimmed `search`, page `0`, other active filters and sort, updated rows and paging metadata, and route query keys; clearing the search reloads unfiltered page `0`; restoring a route with `search` fills the control and sends the filter; paging, sorting, and detail Back keep the search; a no-match search shows `No pilots match this search`, `No airfields match this search`, or `No flights match this search` respectively and no unfiltered row; a failed search keeps the entered value and retry repeats it; and a stale response after a newer query or unmount never renders. Assert Enter submits the form through native form submission for pilots, airfields, and flights, and assert the existing flight filter values, date validation, and copy-flight flows still pass.
- `register-search-browser` in `frontend/tools/browser-check.mjs`: add one ADMIN scenario `register-search-admin` that signs in, searches the pilots, airfields, and flights registers through the real visible controls, asserts the exact `search` query in the observed `GET /api/pilots`, `GET /api/airfields`, and `GET /api/flights` requests, asserts the route query, filtered rows, filtered count, detail navigation and Back restoration, clearing the search, and an empty search result state, and asserts the airfield search control is absent in Map view. Keep every existing browser scenario and guide capture passing. Retain these exact screenshot files under the active run folder's `evidence/` directory and cite each literal full path in the handoff; screenshots remain run evidence, not implementation-commit paths: `harness/runs/<run-id>/evidence/register-search-pilots-1280x900.png` — ADMIN `/pilots` at 1280x900 after a matching pilot search showing the search form and matching row; `harness/runs/<run-id>/evidence/register-search-airfields-1280x900.png` — ADMIN `/airfields` at 1280x900 after a matching airfield search showing the search form and matching row; `harness/runs/<run-id>/evidence/register-search-flights-1280x900.png` — ADMIN `/flights` at 1280x900 after a matching flight search showing the search input and matching row; `harness/runs/<run-id>/evidence/register-search-flights-390x844.png` — ADMIN `/flights` at 390x844 after the same search showing the filter and search controls without page-level horizontal overflow. An Evaluator fresh check rerun writes its own per-pass directory such as `evidence/evaluator-1/` instead of the shared folder.
- `register-search-documentation-review`: update `backend/SPEC.md`, `docs/SPEC.md`, and `frontend/SPEC.md` as described in Scope and contract. Verify that all three parameter descriptions, field lists, visibility rules, empty titles, and excluded endpoints or views agree with the implemented behavior and that no existing model, battery, sort, or filter statement becomes false. Keep guide content and guide capture definitions unchanged. Record the exact search commands and results in the handoff. Update `frontend/tools/user-guide.node-test.mjs` only if the added controls require an existing capture or helper assertion change; keep its capture inventory unchanged.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Backend API annotation changes and generated contract: from `backend/`, run `./gradlew generateOpenApi` and review the ignored `contracts/openapi.yaml`; do not commit it. Run this before the frontend tests because `frontend/src/api/schema.test.ts` reads that generated contract. From `frontend/`, run `npm run api:types`, review the tracked `frontend/src/api/schema.d.ts` diff, and confirm a repeat run leaves it unchanged.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- Profile checks: the execution profile lists `./gradlew generateOpenApi`, `npm run api:types`, and `npm run browser-check`; the runner adds the automatic backend test/Checkstyle and frontend typecheck/test/build checks. Confirm every changed path stays inside the execution profile paths.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`. The Evaluator reruns read-only Prettier check mode with `frontend/node_modules/.bin/prettier --check <exact Markdown paths>` from the repository root; the tool-managed runner's `format-markdown` log provides the write-mode evidence.

## One-time manual verification

None. Backend tests, component tests with the real router, and the configured browser check verify the API filters, visible forms, requests, route query restoration, hidden-airfield exclusion, and desktop and narrow layouts. If the browser check cannot run, report the exact command and failure; do not claim visual verification.

## Acceptance criteria

1. `GET /api/pilots`, `GET /api/airfields`, and `GET /api/flights` accept optional trimmed case-insensitive substring `search` over the defined fields, treat blank as no filter, combine with existing filters and role visibility, apply before sorting and pagination, report filtered totals, never leak a hidden airfield name, and preserve response schemas, authorization, statuses, and read-only behavior. `register-search-api` verifies this.
2. Each of the Pilots, Airfields, and Flights registers shows its defined search control for every authenticated role, applies trimmed searches through the server, resets to page `0`, saves and restores `search` in the route query with paging, sorting, and detail Back navigation, shows the defined no-match title, keeps failure and stale-response behavior, and leaves other registers, the battery Health view, and the airfield Map view unchanged. `register-search-component` and `register-search-browser` verify this.
3. The OpenAPI parameters and tracked frontend types match the exact names, order, optionality, descriptions, and string schemas; a repeat type generation is unchanged. `register-search-openapi-contract` verifies this.
4. The three specifications agree with the implemented behavior, the exact screenshot files exist and are cited in the handoff, and backend tests, Checkstyle, OpenAPI generation, frontend typecheck, tests, production build, and the configured browser check pass.

## Optional: Specification changes

`backend/SPEC.md`, `docs/SPEC.md`, and `frontend/SPEC.md` may change only for register text search on pilots, airfields, and flights, the related parameters, fields, query keys, empty titles, and exclusions. Do not change unrelated product behavior, other register filters, sorting, statistics, calendar, or existing route statements.
