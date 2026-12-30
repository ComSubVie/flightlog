# Feature-T56. Add flying-day summaries and a calendar view

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/SPEC.md",
    "backend/src/main/java/com/flightlog/backend/flight/FlightDayController.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightDayQuery.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightDayResponse.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightDayService.java",
    "backend/src/test/java/com/flightlog/backend/FlightDayApiTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java",
    "backend/src/test/java/com/flightlog/backend/OpenApiResponseRequirednessTest.java",
    "backend/src/test/java/com/flightlog/backend/PilotModelFlightSummaryApiTest.java",
    "docs/SPEC.md",
    "docs/architecture.md",
    "docs/user-guide-content/admin.md",
    "docs/user-guide-content/pilot.md",
    "docs/user-guide-content/viewer.md",
    "frontend/SPEC.md",
    "frontend/src/api/schema.d.ts",
    "frontend/src/api/schema.test.ts",
    "frontend/src/api/types.ts",
    "frontend/src/features/calendar/CalendarView.test.ts",
    "frontend/src/features/calendar/CalendarView.vue",
    "frontend/src/features/calendar/calendar.test.ts",
    "frontend/src/features/calendar/calendar.ts",
    "frontend/src/features/statistics/StatisticsView.test.ts",
    "frontend/src/layouts/AppLayout.test.ts",
    "frontend/src/layouts/AppLayout.vue",
    "frontend/src/router/index.ts",
    "frontend/src/services/flightlogApi.test.ts",
    "frontend/src/services/flightlogApi.ts",
    "frontend/tools/browser-check.mjs"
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

Several flights at the same airfield on one UTC date are not grouped, so FlightLog has no flying-day summaries and no calendar view of flight activity. Add a read-only flying-day summary endpoint, a read-only `/calendar` page with a month grid and flying-day summaries, and navigation for every authenticated role.

### Source

Source: reported missing features in the handoff from another session: "**Fly-day / session grouping.** Several flights at one airfield on one day are not grouped, so 'flying day' summaries and a calendar view are missing."; baseline revision `6d09660e905a7b8ef5aef7c168cf6adb6fb2e1d9` captured immediately before authoring this ticket.

## Scope and contract

- Product-owner decision, 2026-12-30: the owner chose option "A" for Part B rows 1 and 2, with the disposition "Decisions given, continue" (human: Markus Schabel; record `harness/runs/Feature-T56-20261230-1033/human-acceptance.md`). The two existing tests named below are added to `Execution profile.paths` and must change as described.
- Add `GET /api/flight-days` returning one paginated `PageResponse<FlightDayResponse>`. Query parameters are optional `pilotId`, `modelId`, `airfieldId`, and `batteryId` (`integer`, `format: int64`), optional `fromDate` and `toDate` (`string`, `format: date`), and the standard `page` and `size` parameters. There is no `sort` or `order` parameter. `fromDate` starts at `00:00:00Z` on that UTC date and `toDate` includes takeoffs before `00:00:00Z` on the next UTC date, matching the existing flight list bounds. Missing or blank filters apply no filter. A `fromDate` after `toDate` returns `400` with `fromDate must not be after toDate`; non-numeric IDs, invalid dates, and invalid page or size values use the existing standard `400` error. An unknown or unreadable `airfieldId` filter returns an empty page with `200`, matching the flight list. The operation is available to `ADMIN`, `PILOT`, and `VIEWER`, documents exactly `200`, `400`, and `401`, and has no `403`, `404`, or `409`. It writes no row or audit entry.
- `FlightDayResponse` has these required properties and only `airfieldId` and `airfieldName` accept null:
  - `date` (`string`, `format: date`): the UTC takeoff date of every flight in the group.
  - `airfieldId` (required nullable `integer`, `format: int64`) and `airfieldName` (required nullable `string`): the readable airfield identity and name, or both null for the combined hidden-airfield group.
  - `flightCount` (`integer`, `format: int64`, minimum `0`).
  - `totalDurationSeconds` (`integer`, `format: int64`, minimum `0`).
  - `firstTakeoffAt` (`string`, `format: date-time`): the earliest `takeoffAt` in the group.
  - `lastLandingAt` (`string`, `format: date-time`): the latest `takeoffAt + durationSeconds` instant in the group. Every property has a nonblank description covering its UTC grouping, seconds unit, zero behavior, and null behavior. The operation uses tag `Flights`, operation ID `listFlightDays`, and a summary and description that state the UTC date and airfield grouping. Update the complete-inventory allowlist in `backend/src/test/java/com/flightlog/backend/PilotModelFlightSummaryApiTest.java` so `FlightDayResponse` may expose `flightCount` and `totalDurationSeconds` while every other schema keeps the existing restriction.
- Grouping rules: reuse the existing flight filters and flight visibility rules. Group flights whose airfield the caller can read by `(UTC takeoff date, airfieldId)`. Group every matching flight whose airfield the caller cannot read into one hidden group per UTC date with `airfieldId` and `airfieldName` null; never expose hidden identity, names, coordinates, or links. Count and sum every matching flight once, without multiplying by batteries or takeoff/landing counts. A day with no matching flight has no group. Order groups by `date` descending, then by `airfieldName` case-insensitive ascending and `airfieldId` ascending for readable groups, with the hidden group last on its date. Paginate after grouping; `totalElements` and `totalPages` describe the number of groups, not flights. A caller with no matching flights gets `content: []`, `totalElements: 0`, and `totalPages: 0` or the existing zero-page shape. Use the existing `FlightSpecifications` and `FlightRepository` without adding per-row requests.
- Frontend API client and types: add `flightlogApi.flightDays.list(filters)` with the exact query keys `page`, `size`, `pilotId`, `modelId`, `airfieldId`, `batteryId`, `fromDate`, and `toDate`, omitting blank values with the existing query-string helper. Add `FlightDayResponse` and `FlightDayListQuery` aliases in `frontend/src/api/types.ts`. Regenerate the ignored `contracts/openapi.yaml` and tracked `frontend/src/api/schema.d.ts`; do not hand-edit them.
- Add one authenticated route `/calendar` with route name `calendar` as a child of the existing `/` layout in `frontend/src/router/index.ts`, loading `frontend/src/features/calendar/CalendarView.vue`. Add `{ name: 'calendar', label: 'Calendar', icon: CalendarDays }` to the main navigation links in `frontend/src/layouts/AppLayout.vue` after `Flights` and before `Batteries`, using `CalendarDays` from the existing `@lucide/vue` package. Add `calendar: 'Calendar'` to the page label map. Keep every existing navigation link, the Statistics position after Batteries, the `ADMIN`-only `Users & access` link, the shared `Data transfer` link, the sidebar footer, and mobile menu behavior unchanged. `VIEWER`, `PILOT`, and `ADMIN` see the route and link. Add `{ path: 'calendar', name: 'calendar', component: StubPage('calendar') }` to the partial layout router in `frontend/src/features/statistics/StatisticsView.test.ts` so the new `calendar` link resolves, and keep its Statistics remount assertions intact.
- Calendar page in `frontend/src/features/calendar/CalendarView.vue` with helpers in `frontend/src/features/calendar/calendar.ts`:
  - The page has a visible `h1` heading `Calendar` and a visible note `Dates use UTC.` It is read-only for every role: it shows no create, edit, delete, import, export, charge, retire, correction, or association control, requests no mutation endpoint, and writes no audit entry.
  - Month state uses the route query key `month` in exact `YYYY-MM` form. A valid value restores that UTC month; an absent or invalid value uses the current UTC month. `Previous month` and `Next month` controls and a `Today` control update the displayed month and save the valid `month` value with `router.replace`; the month label shows the UTC month name and year (for example `December 2026`). Keep the route query behavior stable on reload and browser Back/Forward.
  - Load the visible month with exactly one `GET /api/flight-days` call sequence for that month using `fromDate` as the first UTC date of the month and `toDate` as the last UTC date of the month, with no other filters. Use the existing `fetchAllPages` helper so all pages load beyond the default page size. Changing the month starts a new request sequence and ignores stale results or errors from earlier months and after unmount.
  - Render a Monday-first month grid with full weekday headings. Each day cell shows its UTC date number; days with one or more groups show the total flight count and total duration for that date across all groups, formatted with the existing `formatDuration`, and link to `/flights` with only `fromDate` and `toDate` set to that date. Days with no flights are non-interactive. Blank leading and trailing cells are non-interactive. Each day cell exposes an accessible name such as `December 5, 2026: 3 flights, 1h 30m` or `December 6, 2026: no flights`.
  - Under the grid show a `Flying days` section listing every group for the displayed month in the API order. Each row shows the UTC date, `airfieldName` or `Hidden airfield`, `flightCount`, and `formatDuration(totalDurationSeconds)`. A readable row links to `/flights` with `fromDate` and `toDate` set to the group date plus `airfieldId=<id>`; a hidden row links only with `fromDate` and `toDate`. Never show a hidden name, ID, airfield link, or coordinates.
  - Show `Loading calendar…` while loading, `No flights in <Month>.` when the month has no groups, and the server message with a `Retry` button that repeats the active month on failure. Keep the month controls usable during error states.
  - Use the existing shared palette and typography without introducing a new text or background color pair. If any new pair is introduced, state the exact background, text size, and a contrast check meeting 4.5:1 for normal text. All controls are keyboard reachable with visible focus, and the page has no horizontal page overflow at 1280 by 900 and 390 by 844 pixels.
- Update `docs/SPEC.md` with the flying-day definition, grouping and UTC rules, hidden group, and calendar behavior. Update `backend/SPEC.md` with the endpoint and response contract. Update `frontend/SPEC.md` with the route, navigation, calendar grid, flying-day list, loading/error/empty states, accessibility, and read-only behavior. Update `docs/architecture.md` frontend route and component descriptions so the Calendar route and view are included and existing route statements stay true. In `docs/user-guide-content/viewer.md`, update the paragraph beginning `Use the sidebar to open **Pilots**, **Models**, **Airfields**, **Flights**, or **Batteries**.` to mention **Calendar** and its read-only flying-day view. In `docs/user-guide-content/admin.md` and `docs/user-guide-content/pilot.md`, add a short Calendar paragraph before the paragraph beginning `Open **Statistics** in the sidebar to review` that explains the month controls, UTC dates, day links, flying-day summaries, and hidden-airfield row. Keep all other guide text and capture definitions unchanged.
- No flight context field, weather lookup, attachment, copy, delete, export/import, backup, migration, or flight-statistics change is part of this ticket. Do not change the existing flight register, filters, sorting, or statistics endpoints.
- Prerequisites: None.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T56.md`
- `harness/tickets/done/Feature-T56.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/SPEC.md`
- `docs/SPEC.md`
- `docs/architecture.md`
- `docs/user-guide-content/admin.md`
- `docs/user-guide-content/pilot.md`
- `docs/user-guide-content/viewer.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`

The backend and frontend source/test paths are covered by the built-in `backend/src/` and `frontend/src/` allowances. The listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `flight-day-api` in `backend/src/test/java/com/flightlog/backend/FlightDayApiTest.java`: create flights at two readable airfields on one UTC date, across two pilots, models, and batteries; assert two readable groups with exact `flightCount`, `totalDurationSeconds`, `firstTakeoffAt`, `lastLandingAt`, `date`, and airfield fields. Group one unreadable private-airfield flight on the same date and assert one hidden group per date with null identity and no other hidden information. Assert that a flight crossing UTC midnight is grouped by its takeoff UTC date, that each flight counts once regardless of batteries or takeoff/landing count, that the group order and tie-breaks match the contract, that pagination cuts groups rather than flights, that all filters combine with AND, that `fromDate`/`toDate` are inclusive UTC bounds, that an inaccessible airfield filter returns an empty `200` page, that invalid IDs, dates, page, size, and reversed dates return the standard `400`, and that `ADMIN`, `PILOT`, and `VIEWER` receive the same groups and zero-flights shape. Assert the call writes no row or audit. Assert the generated schema's exact required properties, nullable set, types, formats, minimums, descriptions, parameter names, locations, explicit `required` booleans, and formats.
- `flight-day-contract` in `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java`, `OpenApiResponseRequirednessTest.java`, and `PilotModelFlightSummaryApiTest.java`: add `GET /api/flight-days` to the protected-operation inventory and the exact paginated-path inventory, assert its documented statuses are only `200`, `400`, and `401`, and update the schema-inventory allowance so `FlightDayResponse` may expose `flightCount` and `totalDurationSeconds` while every other schema keeps the existing restriction. `PilotModelFlightSummaryApiTest.java` must assert the `FlightDayResponse` allowance and the unchanged restriction for every other schema. Keep all other inventory assertions unchanged.
- `calendar-helpers` in `frontend/src/features/calendar/calendar.test.ts`: assert UTC month parsing and formatting for `YYYY-MM`, including leap years, month limits, and invalid values; Monday-first grid cells and leading/trailing blanks; previous, next, and current month transitions across year boundaries; aggregation of multiple groups on one date including hidden and readable groups; day link query keys; flying-day row labels, link queries, and hidden-row behavior.
- `calendar-view` in `frontend/src/features/calendar/CalendarView.test.ts`, `frontend/src/features/calendar/calendar.test.ts`, and `frontend/src/features/statistics/StatisticsView.test.ts`: mount the view with the real router and assert the Calendar route, heading, UTC note, month navigation via `router.replace`, one request sequence for the visible month, all pages loaded above 20 groups, stale month results ignored, loading/empty/error/retry states, day-cell accessible names and links, flying-day rows and hidden-row behavior, keyboard focus order, no mutation requests, and no page overflow at desktop and narrow widths. Update `frontend/src/layouts/AppLayout.test.ts` to assert the Calendar link and label for all roles and its position after Flights and before Batteries, with Statistics still after Batteries. Update `frontend/src/features/statistics/StatisticsView.test.ts` to add the `calendar` stub route to its partial layout router and keep its Statistics remount assertions intact. Update `frontend/src/services/flightlogApi.test.ts` and `frontend/src/api/schema.test.ts` for the new operation and query types.
- `calendar-browser` in `frontend/tools/browser-check.mjs`: add the `calendar-admin` and `calendar-viewer` scenarios with deterministic synthetic flights in a fixed month, including two flights at one airfield on one day and one flight at an unreadable private airfield. Assert the month grid cells, day link navigation to the filtered flight register, flying-day rows including `Hidden airfield` with no hidden identity, empty month and error retry states, keyboard traversal, and no horizontal overflow. Save retained screenshots to the active run folder's `evidence/calendar-desktop.png` at 1280 by 900 and `evidence/calendar-narrow.png` at 390 by 844 showing December 2026 with a day summary, a readable flying-day row, and a `Hidden airfield` row; the handoff must cite those literal paths. An Evaluator fresh check rerun writes to its own per-pass directory such as `evidence/evaluator-1/` instead of the shared folder. Keep every existing scenario passing.
- `calendar-documentation-review`: update the three specification files, `docs/architecture.md`, and the three guide files as described in Scope and contract. Verify that route, navigation, and calendar statements are consistent and record the exact search commands and results in the handoff.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Backend API annotation changes and generated contract: from `backend/`, run `./gradlew generateOpenApi` and review the ignored `contracts/openapi.yaml`; do not commit it. Run this before the frontend tests because `frontend/src/api/schema.test.ts` reads that generated contract. From `frontend/`, run `npm run api:types`, review the tracked `frontend/src/api/schema.d.ts` diff, and confirm a repeat run leaves it unchanged.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- Profile checks: the execution profile lists `./gradlew generateOpenApi`, `npm run api:types`, and `npm run browser-check`; the runner adds the automatic backend test/Checkstyle and frontend typecheck/test/build checks. Confirm every changed path stays inside the execution profile paths.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`. The Evaluator reruns read-only Prettier check mode with `frontend/node_modules/.bin/prettier --check <exact Markdown paths>` from the repository root; the tool-managed runner's `format-markdown` log provides the write-mode evidence.

## One-time manual verification

None. Backend tests, component tests with the real router, and the real-browser scenarios verify grouping, calendar navigation, hidden groups, accessibility, and visual states.

## Acceptance criteria

1. `GET /api/flight-days` groups matching flights by UTC takeoff date and readable airfield, combines unreadable airfields into one hidden group per date, counts and sums exact values, orders and paginates groups as stated, applies the existing filters and date bounds, denies no authenticated role, writes nothing, and exposes the exact schema, parameters, descriptions, and statuses. `flight-day-api` and `flight-day-contract` verify this.
2. `/calendar` is available to every authenticated role from the new navigation link, shows a UTC month grid and `Flying days` summaries, loads all pages for the visible month, updates the `month` query, links correctly to the filtered flight register, and handles loading, empty, error, retry, stale, keyboard, and narrow-layout states. `calendar-helpers`, `calendar-view`, and `calendar-browser` verify this.
3. Generated OpenAPI and tracked frontend types match the new endpoint and query; repeat generation is unchanged; specifications, architecture, and guides are consistent; all stated checks pass; no unrelated behavior or migration changes.

## Optional: Specification changes

`docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `docs/architecture.md`, `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md` may change only for flying-day grouping, the calendar route and page, navigation, UTC date rules, hidden groups, loading/error/empty states, and the guide updates described in Scope and contract. Do not change unrelated product behavior, flight filters, sorting, statistics, or existing route statements beyond adding Calendar.
