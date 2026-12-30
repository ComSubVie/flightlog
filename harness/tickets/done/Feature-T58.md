# Feature-T58. Add global search

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/SPEC.md",
    "backend/src/main/java/com/flightlog/backend/search/SearchController.java",
    "backend/src/main/java/com/flightlog/backend/search/SearchResponse.java",
    "backend/src/main/java/com/flightlog/backend/search/SearchResultResponse.java",
    "backend/src/main/java/com/flightlog/backend/search/SearchService.java",
    "backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java",
    "backend/src/test/java/com/flightlog/backend/SearchApiTest.java",
    "docs/SPEC.md",
    "docs/architecture.md",
    "frontend/SPEC.md",
    "frontend/src/api/schema.d.ts",
    "frontend/src/api/schema.test.ts",
    "frontend/src/api/types.ts",
    "frontend/src/features/search/SearchView.test.ts",
    "frontend/src/features/search/SearchView.vue",
    "frontend/src/features/statistics/StatisticsView.test.ts",
    "frontend/src/layouts/AppLayout.test.ts",
    "frontend/src/layouts/AppLayout.vue",
    "frontend/src/router/index.ts",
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

FlightLog has no global search. Users must open each register and, until the register search work lands, cannot search pilots, airfields, or flights at all. Add one authenticated read-only global search endpoint, one `/search` page, and a desktop global search box with a Search navigation link so every authenticated role can find readable pilots, models, airfields, flights, and batteries from any screen.

### Source

Source: reported missing features in the handoff from another session: "**Search is partial.** Only models and batteries have a search form. Pilots, airfields, and flights (beyond filters) have no text search, and there is no global search."; baseline revision `9c796a3fac3cbfe0030a2e7a8043793c174b3c04` captured immediately before authoring this ticket.

## Scope and contract

- Owner decision, 2026-12-30: the owner approved the proposed defaults, including one server endpoint with a dedicated `/search` page and a topbar search box, grouped matches for pilots, models, airfields, flights, and batteries with at most 10 results per group, existing visibility rules, and no pagination. This ticket covers only global search. Register search, saved views, user preferences, and timezone changes are separate tickets.
- Add `GET /api/search` with one required query parameter `q` (`type: string`, `required: true`, no `format`, no `allowableValues`, no pattern). The operation uses tag `Search`, operation ID `search`, summary `Search readable records`, and the exact description `Returns grouped readable pilots, models, airfields, flights, and batteries matching the trimmed case-insensitive query, with at most 10 results per group and no pagination. Airfields the caller cannot read are excluded, and flight results never reveal hidden airfield identity. All authenticated roles can read it, and the read writes no row or audit entry.` It is available to `ADMIN`, `PILOT`, and `VIEWER` with bearer security. It documents exactly `200` with `SearchResponse`, `400` and `401` with `ApiErrorResponse`, and no `403`, `404`, or `409`. It has no `page`, `size`, `sort`, or other parameter. A missing `q` returns the standard `400` parse error. A present blank or whitespace-only `q` returns `400` with the standard `ApiErrorResponse`, message `q must not be blank`, and field error `q`. Surrounding whitespace is trimmed before matching. The read writes no row or audit entry.
- Matching is a case-insensitive substring match over these exact fields: pilots use non-null `name`, `description`, and `registration`; models use `name`; airfields use non-null `name` and `madbId`; batteries use `name`; flights use `event`, `weather`, the flight's pilot name, the flight's model name, the airfield name only when the caller can read that airfield, and the name of any associated battery. A hidden airfield name must never match a flight and must never appear in any result label or context. Pilots, models, and batteries are readable by every authenticated caller. Airfields use the existing airfield-list visibility rules: `ADMIN` receives all airfields, `VIEWER` receives public airfields, and `PILOT` receives public airfields plus airfields visible through managed profiles, with no access granted by the search. Flights use the existing flight readability and redaction rules. Load candidates and associations without per-row requests.
- `SearchResponse` has exactly the required non-null properties `query`, `pilots`, `models`, `airfields`, `flights`, and `batteries`. `query` is the trimmed search text. Each group is an array of `SearchResultResponse` entries with at most 10 entries and is always present, using an empty array when no result matches. No total counts or pagination metadata are returned. `SearchResultResponse` has exactly the required non-null properties `id` (`integer`, `format: int64`), `label` (`string`), and `context` (`string`, may be an empty string). Every property has a nonblank description. Set the response schema `required` arrays to the complete property sets, and give `SearchResponse.query`, the five group arrays, and the three `SearchResultResponse` fields these exact descriptions: `Trimmed search text used for this response.`; `Up to 10 readable pilot matches ordered by name case-insensitive ascending, then ID ascending; empty when none match.`; `Up to 10 readable model matches ordered by name case-insensitive ascending, then ID ascending; empty when none match.`; `Up to 10 readable airfield matches ordered by name case-insensitive ascending, then ID ascending; empty when none match.`; `Up to 10 visible flight matches ordered by takeoff time descending, then ID ascending; empty when none match. Hidden airfield names never match or appear.`; `Up to 10 readable battery matches ordered by name case-insensitive ascending, then ID ascending; empty when none match.`; `Numeric record identifier for the result link.`; `Primary display label for this result.`; `Secondary display context for this result, or an empty string when none applies.`.
- Result order and display fields are fixed: pilots order by name case-insensitive ascending then ID ascending, with `label` equal to the pilot name and `context` equal to the registration when present or the empty string; models order by name case-insensitive ascending then ID ascending, with `label` equal to the model name and `context` equal to the associated pilot names sorted case-insensitive and joined with `, `; airfields order by name case-insensitive ascending then ID ascending, with `label` equal to the airfield name and `context` equal to `latitude + ", " + longitude` using the existing flight-reference context format; flights order by `takeoffAt` descending then ID ascending, with `label` equal to `pilot name + " · " + model name` and `context` equal to `event` when nonblank or `takeoffAt` as an ISO-8601 UTC instant string otherwise; batteries order by name case-insensitive ascending then ID ascending, with `label` equal to the battery name and `context` equal to the associated pilot names sorted case-insensitive and joined with `, ` followed by `·` and the status name. Apply the 10-entry cap after ordering. A tie keeps the stated ID ascending order.
- Regenerate the ignored `contracts/openapi.yaml` with `./gradlew generateOpenApi`, review it, regenerate the tracked `frontend/src/api/schema.d.ts` with `npm run api:types`, review the diff, and confirm a repeat run leaves it unchanged. Do not hand-edit generated files. Update `backend/SPEC.md` API-boundary wording so the new bounded, grouped search summary is explicitly not a paginated collection, and add the endpoint, parameter, response, ordering, cap, visibility, and status contract. Update `docs/SPEC.md` with global search behavior and visibility. Update `frontend/SPEC.md` with the route, topbar and page search controls, states, result groups, links, and responsive behavior. Update `docs/architecture.md` to name the new search controller, service, and view and keep existing architecture statements true.
- Frontend API and types: add `SearchResultResponse` and `SearchResponse` aliases in `frontend/src/api/types.ts` and `flightlogApi.search.query(q)` in `frontend/src/services/flightlogApi.ts` issuing `GET /api/search` with the exact query key `q` and the generated response type. Do not add local numeric or date validation. Add `frontend/src/features/search/SearchView.vue`, route `/search` with name `search` as an authenticated child of the existing `/` layout in `frontend/src/router/index.ts`, and page label `search: 'Search'`. All authenticated roles can open the route directly and from the navigation.
- AppLayout navigation and topbar in `frontend/src/layouts/AppLayout.vue`: add one `Search` link to the primary navigation after `Overview` and before the `FLIGHT LOG` group, with a lucide `Search` icon, visible for every authenticated role. Add one desktop topbar `form` with `role="search"`, `aria-label="Global search"`, a screen-reader label `Search FlightLog`, a text input `id="global-search-input"` with placeholder `Search FlightLog`, and a visible **Search** submit button. Submitting trims the value and navigates with `router.push` to `/search` with only `q=<trimmed>` when nonblank, or to `/search` with no `q` when blank; it sends no API request itself. At viewport widths at most 680 pixels, hide the topbar form and keep the primary-navigation `Search` link available; keep the existing mobile menu, breadcrumbs, status, date, sidebar footer, build metadata, Users & access visibility, and every existing navigation label and order where this ticket does not change them. Key the search route by `route.path` in the existing route-component key logic so route-query changes do not remount the search view and do not duplicate loads or lose focus.
- Search page in `frontend/src/features/search/SearchView.vue`: show a visible `h1` heading `Search` and one `form` with `role="search"`, `aria-label="Search FlightLog"`, a visible label `Search FlightLog` connected to input `id="global-search-page-input"` with placeholder `Search FlightLog`, and a visible **Search** submit button. Read the route query key `q`. An absent, non-string, or blank value shows the prompt `Enter a search term.` and sends no request. A nonblank trimmed value sends one `GET /api/search?q=...` request, shows `Loading search results…` while pending, shows the server message with a `Retry` button that repeats the active query on failure, and shows `No results match your search.` when every group is empty. Show the visible note `Showing up to 10 matches per group.` with results and the empty-result state. On results, show only non-empty groups in the exact order `Pilots`, `Models`, `Airfields`, `Flights`, `Batteries`, each with an `h2` heading and a list of links to the matching detail routes (`pilot-detail`, `model-detail`, `airfield-detail`, `flight-detail`, `battery-detail`). Each link shows its `label` and, when nonblank, its `context`. Submitting via **Search** or Enter trims the input, uses `router.replace` to save `q` or clear it, and sends at most one request for the resulting query; submitting the same nonblank query reloads it once. Restore the input and active query on load, reload, and browser Back/Forward, ignore stale responses from an earlier query and after unmount, and keep the form usable during loading and error states. Keep the page usable at 1280 by 900 and 390 by 844 pixels with no page-level horizontal overflow, keyboard-reachable controls with visible focus, and the existing palette and typography without introducing a new text color pair. Do not add mutation controls or call any mutation endpoint.
- Keep every existing register, filter, sort, calendar, statistics, data-transfer, user, dashboard, and detail behavior unchanged. Update `frontend/src/features/statistics/StatisticsView.test.ts` so its partial layout router resolves the new `search` route and keep its statistics remount assertions intact. Do not change user-guide content or capture definitions; update `frontend/tools/user-guide.node-test.mjs` only if the added layout or helper requires an existing assertion update, keeping the capture inventory unchanged. Prerequisites: None. Owner implementation order (2026-12-30): this ticket follows Feature-T57 and precedes Feature-T61, Feature-T62, Feature-T63, Feature-T59, and Feature-T60.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T58.md`
- `harness/tickets/done/Feature-T58.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/SPEC.md`
- `docs/SPEC.md`
- `docs/architecture.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`

The backend and frontend source and test paths are covered by the built-in `backend/src/` and `frontend/src/` allowances. `frontend/tools/user-guide.node-test.mjs` is listed so any existing guide capture or helper assertion affected by the new layout can be updated inside this ticket. The listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `global-search-api` in `backend/src/test/java/com/flightlog/backend/SearchApiTest.java`: create pilots, models, airfields, batteries, and flights with mixed-case searchable text, including pilots that match only `name`, only `description`, or only `registration`, models that match `name`, airfields that match `name` or `madbId`, batteries that match `name`, and flights that match only `event`, `weather`, pilot name, model name, readable airfield name, or battery name. Create one private airfield the caller cannot read and a flight on it. Assert `GET /api/search?q=` trims and matches case-insensitively, returns every group array in the required order with exact `label` and `context`, caps each group at 10 after ordering, breaks ties by ID ascending, returns flights in `takeoffAt` descending order, uses an empty array for each nonmatching group, echoes the trimmed `query`, returns the exact schema required properties and descriptions, and includes no hidden airfield name or identity in any matched result or context. Assert the hidden airfield name never causes a flight match for a caller who cannot read it. Assert airfield visibility for `ADMIN`, `PILOT`, and `VIEWER`, including a `PILOT` managed-profile airfield match and an unmanaged private exclusion, and assert permitted role parity for the other groups. Assert missing `q`, blank `q`, and whitespace-only `q` return the specified `400` errors with `ApiErrorResponse`, unauthenticated calls return `401`, and the operation documents exactly `200`, `400`, and `401` with no `403`, `404`, or `409`. Assert the request writes no row or audit entry.
- `global-search-openapi-contract` in `backend/src/test/java/com/flightlog/backend/SearchApiTest.java`, `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java`, and `frontend/src/api/schema.test.ts`: add `GET /api/search` to the complete protected-operation inventory in `FlightLogApiIntegrationTest.java` while keeping the forbidden-operation set unchanged; assert the operation tag, operation ID, summary, description, required query parameter `q` with explicit `required: true`, string schema, no format, and the documented `200`, `400`, and `401` schemas; assert `SearchResponse` and `SearchResultResponse` have the exact property, required, type, format, and description sets; and assert the generated frontend operation and response types. In `frontend/src/services/flightlogApi.test.ts`, assert `flightlogApi.search.query` calls `/api/search` with the exact `q` parameter and returns the generated response type. Confirm a repeat `npm run api:types` generation leaves `frontend/src/api/schema.d.ts` unchanged.
- `global-search-component` in `frontend/src/features/search/SearchView.test.ts`: mount the view with the real router. Assert the heading, form label, input attributes, submit button, blank prompt with no request, one request per submitted nonblank query, trim behavior, route query `q` read and `router.replace` write, loading state, all-group empty state, error state with retry, stale response ignoring after a newer query and after unmount, only non-empty groups in the exact order with headings, exact link targets and visible label and context, and no mutation request. Mount the real keyed layout with the real router and assert changing `q` keeps the search view mounted, keeps the request count at one per query change, and preserves the input and focus behavior. Assert no page-level horizontal overflow at desktop and narrow geometries where the component test measures rendered layout. Update `frontend/src/layouts/AppLayout.test.ts` to assert the `Search` navigation link and page label for every role and its position after `Overview` and before `FLIGHT LOG`, the desktop topbar Global search form and submit navigation for nonblank and blank values without an API request, and the existing navigation, calendar, statistics, footer, build metadata, and role visibility assertions. Update `frontend/src/features/statistics/StatisticsView.test.ts` with a `search` stub route in its partial layout router and keep its Statistics remount assertions intact.
- `global-search-browser` in `frontend/tools/browser-check.mjs`: add the ADMIN scenario `global-search-admin` that signs in, uses the desktop topbar Global search form with a synthetic searchable term, asserts one exact `GET /api/search` request with the trimmed `q`, asserts the `/search?q=...` route, grouped result headings, exact visible labels and contexts, and detail links, opens one result and returns with Back, uses the page search form to submit a different term and an empty-result term, clears the query and asserts the blank prompt with no request, asserts the retry state on a controlled failure, and checks the narrow layout and keyboard traversal. Assert no hidden airfield name or identity appears for a viewer term. Keep every existing browser scenario and guide capture passing. Retain these exact screenshot files under the active run folder's `evidence/` directory and cite each literal full path in the handoff; screenshots remain run evidence, not implementation-commit paths: `harness/runs/<run-id>/evidence/global-search-desktop-1280x900.png` — ADMIN `/search` at 1280x900 with grouped results and visible topbar and page search controls; `harness/runs/<run-id>/evidence/global-search-empty-1280x900.png` — ADMIN `/search` at 1280x900 showing `No results match your search.`; `harness/runs/<run-id>/evidence/global-search-narrow-390x844.png` — ADMIN `/search` at 390x844 showing the page search form and grouped results or prompt without page-level horizontal overflow. An Evaluator fresh check rerun writes its own per-pass directory such as `evidence/evaluator-1/` instead of the shared folder.
- `global-search-documentation-review`: update `backend/SPEC.md`, `docs/SPEC.md`, `frontend/SPEC.md`, and `docs/architecture.md` as described in Scope and contract. Verify the API boundary non-pagination statement, the parameter, response schemas, matching fields, ordering, cap, visibility, hidden-airfield exclusion, route, navigation, topbar and page controls, states, and links are consistent. Keep guide content and capture definitions unchanged. Record the exact search commands and results in the handoff. Update `frontend/tools/user-guide.node-test.mjs` only if an existing helper or capture assertion requires it; keep the capture inventory unchanged.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Backend API annotation changes and generated contract: from `backend/`, run `./gradlew generateOpenApi` and review the ignored `contracts/openapi.yaml`; do not commit it. Run this before the frontend tests because `frontend/src/api/schema.test.ts` reads that generated contract. From `frontend/`, run `npm run api:types`, review the tracked `frontend/src/api/schema.d.ts` diff, and confirm a repeat run leaves it unchanged.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- Profile checks: the execution profile lists `./gradlew generateOpenApi`, `npm run api:types`, and `npm run browser-check`; the runner adds the automatic backend test/Checkstyle and frontend typecheck/test/build checks. Confirm every changed path stays inside the execution profile paths.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`. The Evaluator reruns read-only Prettier check mode with `frontend/node_modules/.bin/prettier --check <exact Markdown paths>` from the repository root; the tool-managed runner's `format-markdown` log provides the write-mode evidence.

## One-time manual verification

None. Backend tests, component tests with the real router, and the configured browser check verify grouped results, visibility, hiding of private airfields, navigation, search states, and desktop and narrow layouts. If the browser check cannot run, report the exact command and failure; do not claim visual verification.

## Acceptance criteria

1. `GET /api/search` requires nonblank `q`, trims and matches case-insensitively over the defined fields, returns the exact grouped `SearchResponse` schema with the fixed labels, contexts, ordering, and 10-entry cap, respects airfield and flight visibility without exposing hidden airfields, documents exactly `200`, `400`, and `401`, and writes nothing. `global-search-api` and `global-search-openapi-contract` verify this.
2. Every authenticated role can reach `/search` from the Search navigation link and desktop topbar search form; the page shows the blank prompt, loading, grouped results, empty result, error with retry, query restoration, stale-result ignoring, exact result links, and responsive accessibility states. `global-search-component` and `global-search-browser` verify this.
3. The OpenAPI contract and tracked frontend types match the new operation and schemas; repeat type generation is unchanged; specifications and architecture agree; the listed screenshot files exist and are cited; backend tests, Checkstyle, OpenAPI generation, frontend typecheck, tests, production build, and the configured browser check pass; unrelated behavior remains unchanged.

## Optional: Specification changes

`backend/SPEC.md`, `docs/SPEC.md`, `frontend/SPEC.md`, and `docs/architecture.md` may change only for the global search endpoint, schemas, visibility, capped grouping, `/search` route, navigation, topbar and page search controls, states, and links. Do not change unrelated product behavior, register filters, sorting, statistics, calendar, or existing route statements.
