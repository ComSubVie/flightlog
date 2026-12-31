# Feature-T60. Add user theme and timezone preferences

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/SPEC.md",
    "backend/src/main/java/com/flightlog/backend/flight/FlightStatisticsDayResponse.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightStatisticsMonthResponse.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightStatisticsPeriodResponse.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightStatisticsResponse.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightStatisticsService.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightStatisticsTimePatternsResponse.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightStatisticsTimelineResponse.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightStatisticsYearOverYearResponse.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightStatisticsYearResponse.java",
    "backend/src/main/java/com/flightlog/backend/flight/ResourceStatisticsCalculator.java",
    "backend/src/main/java/com/flightlog/backend/model/ModelStatisticsActivityResponse.java",
    "backend/src/main/java/com/flightlog/backend/model/ModelStatisticsResponse.java",
    "backend/src/main/java/com/flightlog/backend/model/ModelStatisticsService.java",
    "backend/src/main/java/com/flightlog/backend/model/ModelStatisticsSummaryResponse.java",
    "backend/src/main/java/com/flightlog/backend/pilot/PilotListSort.java",
    "backend/src/main/java/com/flightlog/backend/pilot/PilotResponse.java",
    "backend/src/main/java/com/flightlog/backend/pilot/PilotService.java",
    "backend/src/main/java/com/flightlog/backend/pilot/PilotStatisticsActivityResponse.java",
    "backend/src/main/java/com/flightlog/backend/pilot/PilotStatisticsResponse.java",
    "backend/src/main/java/com/flightlog/backend/pilot/PilotStatisticsService.java",
    "backend/src/main/java/com/flightlog/backend/pilot/PilotStatisticsSummaryResponse.java",
    "backend/src/main/java/com/flightlog/backend/preference/ThemePreference.java",
    "backend/src/main/java/com/flightlog/backend/preference/UserPreference.java",
    "backend/src/main/java/com/flightlog/backend/preference/UserPreferenceRepository.java",
    "backend/src/main/java/com/flightlog/backend/preference/UserPreferenceService.java",
    "backend/src/main/java/com/flightlog/backend/preference/UserPreferencesController.java",
    "backend/src/main/java/com/flightlog/backend/preference/UserPreferencesRequest.java",
    "backend/src/main/java/com/flightlog/backend/preference/UserPreferencesResponse.java",
    "backend/src/main/resources/db/migration/V15__add_user_preferences.sql",
    "backend/src/test/java/com/flightlog/backend/DatabaseMigrationTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightStatisticsApiTest.java",
    "backend/src/test/java/com/flightlog/backend/OpenApiResponseRequirednessTest.java",
    "backend/src/test/java/com/flightlog/backend/PilotModelFlightSummaryApiTest.java",
    "backend/src/test/java/com/flightlog/backend/PilotModelStatisticsApiTest.java",
    "backend/src/test/java/com/flightlog/backend/UserPreferencesApiTest.java",
    "backend/src/test/java/com/flightlog/backend/UserTimezoneStatisticsApiTest.java",
    "docs/SPEC.md",
    "docs/architecture.md",
    "frontend/SPEC.md",
    "frontend/src/api/schema.d.ts",
    "frontend/src/api/schema.test.ts",
    "frontend/src/api/types.ts",
    "frontend/src/components/AsyncState.vue",
    "frontend/src/components/ChartTooltip.vue",
    "frontend/src/components/FormField.vue",
    "frontend/src/components/ModelImage.vue",
    "frontend/src/components/PaginationBar.vue",
    "frontend/src/features/attachments/AttachmentSection.vue",
    "frontend/src/features/batteries/BatteryHealthChart.vue",
    "frontend/src/features/batteries/BatteryHealthView.test.ts",
    "frontend/src/features/batteries/BatteryHealthView.vue",
    "frontend/src/features/calendar/CalendarView.vue",
    "frontend/src/features/dashboard/DashboardView.vue",
    "frontend/src/features/dataTransfer/DataTransferView.vue",
    "frontend/src/features/maintenance/MaintenanceHistoryItem.vue",
    "frontend/src/features/preferences/PreferencesView.test.ts",
    "frontend/src/features/preferences/PreferencesView.vue",
    "frontend/src/features/resources/AirfieldMap.vue",
    "frontend/src/features/resources/ModelImageField.vue",
    "frontend/src/features/resources/ResourceDetailView.vue",
    "frontend/src/features/resources/ResourceEditor.vue",
    "frontend/src/features/resources/ResourceListView.vue",
    "frontend/src/features/resources/ResourceStatisticsSection.test.ts",
    "frontend/src/features/resources/ResourceStatisticsSection.vue",
    "frontend/src/features/savedViews/SavedViewsControl.vue",
    "frontend/src/features/search/SearchView.vue",
    "frontend/src/features/statistics/FlightTimeline.test.ts",
    "frontend/src/features/statistics/FlightTimeline.vue",
    "frontend/src/features/statistics/StatisticsBarChart.vue",
    "frontend/src/features/statistics/StatisticsView.test.ts",
    "frontend/src/features/statistics/StatisticsView.vue",
    "frontend/src/features/statistics/flightStatistics.test.ts",
    "frontend/src/features/statistics/flightStatistics.ts",
    "frontend/src/features/users/UserManagementView.vue",
    "frontend/src/layouts/AppLayout.test.ts",
    "frontend/src/layouts/AppLayout.vue",
    "frontend/src/main.ts",
    "frontend/src/router/index.ts",
    "frontend/src/services/flightlogApi.test.ts",
    "frontend/src/services/flightlogApi.ts",
    "frontend/src/stores/preferences.test.ts",
    "frontend/src/stores/preferences.ts",
    "frontend/src/style.css",
    "frontend/src/theme.test.ts",
    "frontend/src/theme.ts",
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

FlightLog has no user preferences. The theme is fixed to light, and every statistics date, weekday, hour, month, and year, plus the pilot `lastFlightDate`, is derived in UTC. A pilot outside UTC sees shifted hour-of-day and last-flight-date values and cannot choose a dark theme. Add private per-user theme and timezone preferences, apply the chosen theme across the application, and derive statistics and pilot last-flight dates from the caller's preferred timezone while keeping the calendar, flying-day grouping, and explicit date filters in UTC.

### Source

Source: reported missing features in the handoff from another session: "**User preferences** such as theme and a **timezone**. All statistics currently derive calendar dates, weekdays, and hours from UTC; a pilot in a non-UTC zone sees shifted hour-of-day and "last flight date" values."; baseline revision `c2c95292bde5a42b15fda0f0f98bc5787fa1d30e` captured immediately before authoring this ticket.

## Scope and contract

- Owner decision, 2026-12-30: the owner approved the proposed defaults, including Light, Dark, and System themes with default System; an IANA timezone preference with default UTC; per-user server-side storage; and applying the timezone only to flight statistics, pilot and model statistics, and the pilot `lastFlightDate`. This ticket keeps the calendar and flying-day grouping in UTC and keeps explicit `fromDate` and `toDate` filter bounds in UTC. Global search, register search, and saved views are separate tickets.
- Add one new table through `backend/src/main/resources/db/migration/V15__add_user_preferences.sql` for one preference row per user account. V15 must follow Feature-T61's V12, Feature-T63's V13, and Feature-T59's V14 so the main migration version sequence stays ordered; do not renumber or edit an applied migration. The table stores the user foreign key with `on delete cascade`, a theme value constrained to `LIGHT`, `DARK`, or `SYSTEM`, a timezone value of at most 64 characters, an ID, a version, and a unique transfer key. No row is created for existing users; a missing row means the default theme `SYSTEM` and default timezone `UTC`. Deleting an account or a backup Replace that deletes users also removes that user's preference row through the cascade. Preferences are not part of the version-1 backup document, and backup export and import schemas remain unchanged.
- `ThemePreference` has exactly `LIGHT`, `DARK`, and `SYSTEM`. `GET /api/me/preferences` returns one `UserPreferencesResponse` for the authenticated user and writes nothing. When no row exists it returns `theme: SYSTEM` and `timezone: UTC` without creating a row. The operation uses tag `Preferences`, operation ID `getMyPreferences`, summary `Get my preferences`, and description `Returns the authenticated user's theme and timezone preferences. When no preference row exists, returns the default theme SYSTEM and timezone UTC without writing a row. All authenticated roles can read only their own preferences.` It documents `200` with `UserPreferencesResponse`, `400` and `401` with `ApiErrorResponse`, and no `403`, `404`, or `409`.
- `PUT /api/me/preferences` replaces the authenticated user's preferences and returns `200` with `UserPreferencesResponse`. The request is `UserPreferencesRequest` with exactly required `theme` and `timezone` properties. `theme` must be `LIGHT`, `DARK`, or `SYSTEM`; a missing, null, or invalid theme returns `400` with the standard `ApiErrorResponse`, and unknown enum text uses the standard parse error. `timezone` is a required string; trim surrounding whitespace, require a nonblank value of at most 64 characters after trimming, and require an exact case-sensitive match to one of the Java `ZoneId.getAvailableZoneIds()` values, which includes `UTC`. A missing, null, blank, overlong, unknown, offset-only, or differently cased timezone returns `400` with message `Timezone must be a valid IANA timezone` and field error `timezone` with the same message. Store the trimmed timezone and the exact theme. A repeated update changes the same row and does not create a duplicate. Updating preferences does not invalidate sessions, changes no account field, role, or password, and writes no audit entry. The operation uses tag `Preferences`, operation ID `updateMyPreferences`, summary `Update my preferences`, and description `Replaces the authenticated user's theme and timezone preferences and returns them. Theme must be LIGHT, DARK, or SYSTEM; timezone is trimmed and must be one of the Java ZoneId available IANA identifiers or UTC. Invalid input returns 400. All authenticated roles can update only their own preferences, sessions stay valid, and no audit entry is written.` It documents `200` with `UserPreferencesResponse`, `400` and `401` with `ApiErrorResponse`, and no `403`, `404`, or `409`.
- `UserPreferencesResponse` has exactly the required non-null properties `theme` (`ThemePreference`) and `timezone` (`string`). `UserPreferencesRequest` has exactly the required non-null properties `theme` (`ThemePreference`) and `timezone` (`string`, `minLength: 1`, `maxLength: 64`, no `format`, no pattern). Set the response schema `required` array to both properties and the request schema `required` array to both properties. Use these exact property descriptions: response `theme` `Preferred color theme; SYSTEM follows the operating system theme and is the default.`; response `timezone` `Preferred IANA timezone identifier; UTC is the default.`; request `theme` `Theme preference: LIGHT, DARK, or SYSTEM.`; request `timezone` `Trimmed IANA timezone identifier from the Java ZoneId available set, at most 64 characters; blank, unknown, or offset-only values return 400.`. Regenerate the ignored `contracts/openapi.yaml` with `./gradlew generateOpenApi`, review it, regenerate the tracked `frontend/src/api/schema.d.ts` with `npm run api:types`, review the diff, and confirm a repeat run leaves it unchanged. Do not hand-edit generated files.
- Add `UserPreferenceService` as the single source of the authenticated caller's preference values. It returns the default `SYSTEM` theme and `UTC` timezone when no row exists, falls back to `UTC` when no authenticated caller exists, and exposes the caller's `ZoneId`. Inject it into the services that derive dates so the database read is not duplicated per response row. `FlightStatisticsService`, `PilotStatisticsService`, `ModelStatisticsService`, and `PilotService` use the caller's preferred timezone. Do not change `FlightDayService`, the calendar helpers, `FlightSpecifications` date bounds, flight export or import date bounds, or any other UTC date filter.
- Flight statistics timezone behavior: `GET /api/flight-statistics` derives every `timeline.daily` date, `timeline.monthly` year and month, `timePatterns.weekdays` weekday, `timePatterns.hours` takeoff hour, `timePatterns.months` month, and `yearOverYear.years` year and `months` from the stored `takeoffAt` instant in the caller's preferred timezone. Keep the zero-filled continuous local-date, local-month, and local-year ranges, ordering, counts, durations, rankings, duration distribution, battery usage, redaction, and empty shapes unchanged. The `fromDate` and `toDate` query filters remain inclusive UTC date bounds starting at `00:00:00Z` and ending before `00:00:00Z` on the next UTC date; a takeoff can therefore belong to a filter date different from the calendar date shown in a local-timezone bucket. A caller with no preference or with `UTC` receives the exact previous UTC result.
- Pilot and model statistics timezone behavior: `GET /api/pilots/{id}/statistics` and `GET /api/models/{id}/statistics` derive `summary.firstFlightDate`, `summary.lastFlightDate`, the inclusive `monthly` local-month range, and the inclusive `daily` local-date range from the caller's preferred timezone. `PilotStatisticsSummaryResponse.currentYear` and `currentYearFlightCount` use the preferred-timezone calendar year and local takeoff dates, `PilotStatisticsActivityResponse.longestStreakDays`, `latestStreakDays`, and `busiestDay` use local dates, and `ModelStatisticsActivityResponse.flightsSinceLastMaintenance` counts matching flights whose preferred-timezone takeoff date is strictly after `lastMaintenanceDate`. `ModelStatisticsActivityResponse.lastMaintenanceDate` remains the stored maintenance date and is not shifted. Keep all totals, averages, durations, rankings, hidden-airfield grouping, null behavior, and zero behavior unchanged. A caller with no preference or with `UTC` receives the exact previous UTC result.
- Pilot `lastFlightDate` timezone behavior: every operation that emits `PilotResponse`, including list, get, create, update, manager add and remove, image upload and delete, returns `lastFlightDate` as the date of the latest matching `takeoffAt` in the caller's preferred timezone, or null when the pilot has no flights. `GET /api/pilots` sorting by `lastFlightDate` compares those preferred-timezone dates while keeping null ordering, ties, other sort keys, pagination, and error behavior unchanged. Change the `PilotResponse.lastFlightDate` description to the exact text `Date of the latest recorded flight for this pilot in the caller's preferred timezone, or null when the pilot has no recorded flights.`.
- Rewrite every OpenAPI description in the affected flight, pilot, and model statistics response schemas that currently says `UTC` for a derived date, weekday, hour, month, year, streak, busiest day, current year, or `flightsSinceLastMaintenance` so it names the caller's preferred timezone and keeps its units, zero behavior, null behavior, and other wording. Keep the UTC descriptions for `FlightDayResponse`, the calendar route, `fromDate` and `toDate` query parameters, flight export/import, and every unrelated endpoint. Update the exact-description assertions in `FlightStatisticsApiTest.java`, `PilotModelStatisticsApiTest.java`, `PilotModelFlightSummaryApiTest.java`, and `OpenApiResponseRequirednessTest.java` to match the generated contract, and keep every default-UTC runtime assertion passing.
- Frontend API and types: add `ThemePreference`, `UserPreferencesResponse`, and `UserPreferencesRequest` aliases in `frontend/src/api/types.ts` and `flightlogApi.preferences.get()` and `flightlogApi.preferences.update(data)` in `frontend/src/services/flightlogApi.ts` using the generated types and exact `/api/me/preferences` route. Add `frontend/src/theme.ts` with theme resolution and application behavior and `frontend/src/stores/preferences.ts` with preference state. The store keeps `theme` default `SYSTEM`, `timezone` default `UTC`, and loading, loaded, and error state; `load()` sends at most one GET for concurrent callers, skips the request once loaded, keeps defaults on failure, and allows retry; `save()` sends one PUT, applies the returned preferences on success, and leaves the stored values unchanged on failure; `reset()` restores defaults and the system theme. Apply the resolved theme as a root document attribute for `LIGHT`, `DARK`, and `SYSTEM`; `SYSTEM` reads `prefers-color-scheme` and updates live while subscribed, treating a missing media query as light. `frontend/src/main.ts` applies `SYSTEM` before the first route renders so login and registration follow the operating system theme. `AppLayout.vue` loads preferences for an authenticated session, applies the stored theme, and resets preferences and returns to the system theme when the layout unmounts.
- Add one authenticated route `/preferences` with route name `preferences` as a child of the existing `/` layout in `frontend/src/router/index.ts`, loading `frontend/src/features/preferences/PreferencesView.vue`. Add one `Preferences` link to the `ADMINISTRATION` group in `frontend/src/layouts/AppLayout.vue` after `Data transfer`, using a `Settings` icon from the existing `@lucide/vue` package and visible to every authenticated role. Add `preferences: 'Preferences'` to the page label map. Keep every existing navigation link, label, position, role visibility, mobile menu, breadcrumb, status, date, sidebar footer, and build metadata unchanged. Add a `preferences` stub route to the partial layout router in `frontend/src/features/statistics/StatisticsView.test.ts` and install Pinia or mock the preferences store in `AppLayout.test.ts` and `StatisticsView.test.ts` so the layout can render without an unmocked request. Update `AppLayout.test.ts` for the new link, route label, and preference loading behavior while keeping every existing assertion intact.
- Preferences page in `frontend/src/features/preferences/PreferencesView.vue`: show a visible `h1` heading `Preferences`, a `Loading preferences…` state, and a load-error state with the server message and a `Retry` button that reloads. Show the form only after preferences load. The form has a visible label `Theme` connected to a select with `id="preferences-theme"` and options `Light` (`LIGHT`), `Dark` (`DARK`), and `System` (`SYSTEM`); a visible label `Timezone` connected to a text input with `id="preferences-timezone"`, `list="preferences-timezone-options"`, placeholder `Europe/Vienna`, and the visible hint `Use an IANA timezone name such as Europe/Vienna.`; a datalist with `UTC` and, when `Intl.supportedValuesOf('timeZone')` is available, its sorted unique values; and a visible **Save preferences** submit button. The timezone input accepts any server-valid IANA identifier and does not limit validation to the datalist. Submitting trims the timezone and sends one PUT for the selected theme and trimmed timezone. While saving, disable only **Save preferences** and show `Saving preferences…` in a `role="status"` element. On success, show `Preferences saved.` in a `role="status"` element, update the form to the saved values, apply the theme immediately, and keep focus on **Save preferences**. On failure, remove the saving status, keep the entered theme and timezone, show the server message in a `role="alert"` element, show a field error next to each field whose name appears in `fieldErrors`, and keep focus on **Save preferences**. Selecting a theme does not apply it until a successful save. Keep all controls keyboard reachable with visible focus and no page-level horizontal overflow at 1280 by 900 and 390 by 844 pixels. Do not add a cancel action.
- Theme presentation: apply the chosen theme to every authenticated and unauthenticated view, including login, registration, sidebar, topbar, page background, cards and panels, table headers and rows, modal and dialog panels, inputs and selects, buttons, status chips, banners, chart surfaces, chart gridlines, chart series, chart labels and legends, chart tooltips, map overlays and fallbacks, attachments, and preference controls. Preserve the exact existing computed light-theme colors for every surface and control; the sidebar may keep its existing dark palette in both themes. Use the exact dark-theme core values page background `#101713`, surface `#18231d`, raised surface `#1f2d25`, border `#35473c`, primary text `#edf2ed`, secondary text `#a9b8ad`, accent `#f08a63`, on-accent `#1a241e`, success text on background `#a7d59a` on `#1f3a2a`, warning `#f0c48a` on `#3a2d1b`, danger `#f2a79a` on `#3f221f`, and neutral `#c2ccc4` on `#27332c`. In dark theme, all existing 9 to 13 pixel text, chart labels, legends, form and status text must meet a contrast ratio of at least 4.5:1 against its actual background, and display text at 22 pixels or more plus non-text chart marks, borders, and focus indicators must meet at least 3:1. Introduce the theme through the shared stylesheet and shared presentation rules; replace hardcoded colors in the listed frontend files with the shared theme values. Add a durable real-browser contrast check for representative dark-theme text and marks on the page, topbar, card, table, form control, modal panel, status chip, chart tooltip, and chart surface backgrounds. For light-theme preservation, the comparison baseline is the exact pre-change computed light-theme color of each named view and control; compare before and after at the same viewport and with the same content while varying only the theme implementation, and require every light-theme computed color to remain unchanged.
- Statistics presentation: change the shared chart descriptions to the exact values `Flight counts per calendar day in your preferred timezone from the matching flights; intensity is supplementary and the data table lists every day.` for `calendarHeatmap`, `Number of matching flights per calendar month in your preferred timezone; values are whole flight counts.` for `monthlyFlights`, `Flight hours per calendar month in your preferred timezone; values are totalDurationSeconds divided by 3600 to one decimal place.` for `monthlyFlightHours`, `Number of matching flights per weekday in your preferred timezone; values are whole flight counts.` for `weekdayFlights`, `Number of matching flights per takeoff hour in your preferred timezone; values are whole flight counts.` for `hourFlights`, and `Number of matching flights per calendar month in your preferred timezone; values are whole flight counts.` for `monthFlights`. Change the axis labels to the exact values `Month (preferred timezone)`, `Weekday (preferred timezone)`, and `Hour (preferred timezone)`. Use the new month axis label in `FlightTimeline.vue` and `ResourceStatisticsSection.vue` and the new hour and month column labels in `StatisticsView.vue`. Keep the calendar page text `Dates use UTC.`, the UTC calendar grid, and flying-day rows unchanged. Update `FlightTimeline.test.ts`, `ResourceStatisticsSection.test.ts`, `StatisticsView.test.ts`, and `flightStatistics.test.ts` for the new labels and descriptions, and keep every other chart, tooltip, and data-table assertion passing.
- Update `docs/SPEC.md` so the flight statistics, pilot and model statistics, and pilot `lastFlightDate` rules name the caller's preferred timezone, including `currentYear`, streaks, `busiestDay`, and `flightsSinceLastMaintenance`, while the calendar, flying-day grouping, and explicit UTC `fromDate`/`toDate` bounds stay UTC. Update the statements that every caller receives the same time groups so totals and non-time values remain role-equal while time buckets follow each caller's preference. Update `backend/SPEC.md` for the preference endpoints, schemas, validation, defaults, cascade, backup exclusion, migration rule, timezone-derived statistics, UTC date filters, and pilot date behavior. Update `frontend/SPEC.md` for the preferences route, navigation, form, states, focus, theme application, statistics labels, and preserved calendar UTC text. Update `docs/architecture.md` for the preference controller, service, repository, table, store, theme helper, preferences view, and timezone-derived statistics so existing statements stay true. Keep guide content and capture definitions unchanged. If a component added by another ticket contains hardcoded colors outside this profile, record it as follow-up instead of editing it outside the profile. Prerequisites: Feature-T57, Feature-T58, Feature-T59, Feature-T61, Feature-T62, and Feature-T63 must be complete so the final search, saved-view, and weather UI exists and the migration sequence V12 (Feature-T61), V13 (Feature-T63), and V14 (Feature-T59) is in place before this ticket adds V15.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T60.md`
- `harness/tickets/done/Feature-T60.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/SPEC.md`
- `docs/SPEC.md`
- `docs/architecture.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`

The backend and frontend source, test, migration, and style paths are covered by the built-in `backend/src/` and `frontend/src/` allowances. `frontend/tools/user-guide.node-test.mjs` is listed so any existing guide capture or helper assertion affected by the theme or layout can be updated inside this ticket. The listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `preferences-api` in `backend/src/test/java/com/flightlog/backend/UserPreferencesApiTest.java`: assert `GET /api/me/preferences` returns `SYSTEM` and `UTC` defaults without creating a row for `ADMIN`, `PILOT`, and `VIEWER`; assert `PUT /api/me/preferences` creates one row, returns the trimmed timezone and theme, updates the same row on a second call without a duplicate, and leaves sessions valid; assert every valid theme and representative timezones including `UTC`, `Europe/Vienna`, `America/New_York`, and an `Etc/` identifier succeed; assert missing, blank, whitespace-only, over-64-character, unknown, offset-only (`+02:00` and `Z`), and differently cased timezones return `400` with message `Timezone must be a valid IANA timezone` and field error `timezone`; assert missing, null, and unknown themes return `400` with the standard shape; assert separate users have separate preferences and every role can update only its own; assert unauthenticated calls return `401`; assert the operations document exactly `200`, `400`, and `401` with no `403`, `404`, or `409`; assert the exact response and request schemas, required sets, enum values, `timezone` bounds, and descriptions; assert the writes create no audit entry and change no account, role, or password; and assert deleting a user removes its preference row through the database cascade and a recreated user starts at the defaults.
- `timezone-statistics-api` in `backend/src/test/java/com/flightlog/backend/UserTimezoneStatisticsApiTest.java`: create flights around UTC midnight and local-date boundaries and users with `UTC`, `Europe/Vienna`, and `America/New_York` preferences. Assert flight statistics timeline daily and monthly buckets, weekday, hour, month, and year-over-year buckets use the caller's preferred timezone, keep continuous local ranges and counts, and leave totals, duration distribution, rankings, and battery usage equal across preferences. Assert pilot and model statistics first and last dates, daily and monthly ranges, streaks, `busiestDay`, `currentYear`, `currentYearFlightCount`, and `flightsSinceLastMaintenance` use the preferred-timezone local dates while `lastMaintenanceDate` is not shifted. Assert every `PilotResponse` operation and list, get, create, update, manager, and image response returns `lastFlightDate` in the caller's preferred timezone and that pilot `lastFlightDate` sorting uses those dates with unchanged null and tie behavior. Assert explicit `fromDate` and `toDate` filters remain inclusive UTC bounds even when a local bucket date differs, and assert `GET /api/flight-days` and its group dates remain UTC under a non-UTC preference. Assert two users with different preferences receive different time groups and the same totals and non-time values for the same matching flights, and assert a user without a preference or with `UTC` receives the unchanged UTC result.
- `preferences-contract-and-migration` in `backend/src/test/java/com/flightlog/backend/UserPreferencesApiTest.java`, `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java`, `backend/src/test/java/com/flightlog/backend/DatabaseMigrationTest.java`, `backend/src/test/java/com/flightlog/backend/FlightStatisticsApiTest.java`, `backend/src/test/java/com/flightlog/backend/PilotModelStatisticsApiTest.java`, `backend/src/test/java/com/flightlog/backend/PilotModelFlightSummaryApiTest.java`, `backend/src/test/java/com/flightlog/backend/OpenApiResponseRequirednessTest.java`, and `frontend/src/api/schema.test.ts`: add `GET /api/me/preferences` and `PUT /api/me/preferences` to the protected-operation inventory while keeping the forbidden set unchanged; assert the exact operation IDs, tags, summaries, descriptions, schemas, required properties, enum values, `timezone` bounds, and description text; update the exact description assertions for `PilotResponse.lastFlightDate` and every affected statistics schema to the preferred-timezone wording while preserving all UTC assertions for `FlightDayResponse`, date filters, and unrelated endpoints; update `DatabaseMigrationTest` for V15, the latest-version and migration-count assertions, and the new table's columns, unique constraints, and cascade foreign key; assert the new table applies on a fresh database and preserves existing rows without backfilling preference rows; assert `frontend/src/api/schema.test.ts` generated preference types and schema sets. In `frontend/src/services/flightlogApi.test.ts`, assert `preferences.get` and `preferences.update` call the exact route and generated types. Confirm a repeat `npm run api:types` generation leaves `frontend/src/api/schema.d.ts` unchanged.
- `preferences-theme-component` in `frontend/src/theme.test.ts`, `frontend/src/stores/preferences.test.ts`, `frontend/src/features/preferences/PreferencesView.test.ts`, `frontend/src/layouts/AppLayout.test.ts`, and `frontend/src/features/statistics/StatisticsView.test.ts`: assert `LIGHT`, `DARK`, and `SYSTEM` resolution and root attribute application, `SYSTEM` media-query changes and unsubscribe behavior, and the missing-media fallback. Assert the store defaults, one deduplicated GET, loaded no-op, load failure and retry, PUT success and failure state preservation, theme application on success, and reset behavior. Assert the Preferences route, heading, labels, options, datalist, loading, load error with retry, save pending, success status, failure alert and field errors, unchanged entered values on failure, focus end states, and no mutation request before submit. Assert the sidebar `Preferences` link for every role and its position after `Data transfer`, the page label, and that existing navigation and footer assertions still pass. Update the partial layout router in `StatisticsView.test.ts` and its preference mock or Pinia setup without changing the Statistics remount assertions.
- `theme-contrast-browser` in `frontend/tools/browser-check.mjs`: add the ADMIN scenario `preferences-admin` that signs in, opens Preferences from the sidebar, asserts the form and defaults, saves `DARK` and a non-UTC timezone, asserts one exact `PUT /api/me/preferences` request, asserts the success status and root dark theme, reloads and asserts the saved values and theme remain, changes to `SYSTEM` and emulates `prefers-color-scheme` dark and light with CDP and asserts the root theme follows, returns to `DARK`, checks representative dark-theme text and marks with a computed contrast check against the required 4.5:1 and 3:1 targets on the page, topbar, card, table, form control, modal, status chip, chart tooltip, and chart surface backgrounds, asserts no page-level horizontal overflow at 1280 by 900 and 390 by 844 pixels, and asserts that a failed save keeps the entered values and shows the server alert. Keep every existing browser scenario and guide capture passing. Retain these exact screenshot files under the active run folder's `evidence/` directory and cite each literal full path in the handoff; screenshots remain run evidence, not implementation-commit paths: `harness/runs/<run-id>/evidence/preferences-light-1280x900.png` — ADMIN `/preferences` at 1280x900 in light theme showing the theme and timezone form; `harness/runs/<run-id>/evidence/preferences-dark-1280x900.png` — ADMIN `/preferences` at 1280x900 in dark theme after saving; `harness/runs/<run-id>/evidence/preferences-dark-390x844.png` — ADMIN `/preferences` at 390x844 in dark theme without page-level horizontal overflow; `harness/runs/<run-id>/evidence/dashboard-dark-1280x900.png` — ADMIN dashboard at 1280x900 in dark theme showing the themed topbar, cards, table, and chart surfaces. An Evaluator fresh check rerun writes its own per-pass directory such as `evidence/evaluator-1/` instead of the shared folder.
- `preferences-statistics-labels-component` in `frontend/src/features/statistics/FlightTimeline.test.ts`, `frontend/src/features/resources/ResourceStatisticsSection.test.ts`, `frontend/src/features/statistics/StatisticsView.test.ts`, and `frontend/src/features/statistics/flightStatistics.test.ts`: assert the exact preferred-timezone descriptions and axis labels `Month (preferred timezone)`, `Weekday (preferred timezone)`, and `Hour (preferred timezone)`; assert `StatisticsView` uses the new hour and month column labels; assert `FlightTimeline` and `ResourceStatisticsSection` use the new month axis label; and assert the calendar UTC text, UTC grid, and all other chart and data-table assertions remain unchanged.
- `preferences-documentation-review`: update `backend/SPEC.md`, `docs/SPEC.md`, `frontend/SPEC.md`, and `docs/architecture.md` as described in Scope and contract. Verify that every statistics and pilot `lastFlightDate` statement names the preferred timezone, every calendar, flying-day, and explicit date-filter statement still states UTC, the role-parity wording matches the new time-group behavior, the preference endpoints and defaults are complete, and the theme and statistics label statements match the implementation. Keep guide content and capture definitions unchanged. Record the exact search commands and results in the handoff. Update `frontend/tools/user-guide.node-test.mjs` only if an existing helper or capture assertion requires it; keep the capture inventory unchanged.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Backend API annotation changes and generated contract: from `backend/`, run `./gradlew generateOpenApi` and review the ignored `contracts/openapi.yaml`; do not commit it. Run this before the frontend tests because `frontend/src/api/schema.test.ts` reads that generated contract. From `frontend/`, run `npm run api:types`, review the tracked `frontend/src/api/schema.d.ts` diff, and confirm a repeat run leaves it unchanged.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- Migration checks: from `backend/`, run `./gradlew test` including `DatabaseMigrationTest`, and confirm V15 applies on a fresh database and preserves existing rows. Do not edit an applied migration.
- Profile checks: the execution profile lists `./gradlew generateOpenApi`, `npm run api:types`, and `npm run browser-check`; the runner adds the automatic backend test/Checkstyle and frontend typecheck/test/build checks. Confirm every changed path stays inside the execution profile paths.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`. The Evaluator reruns read-only Prettier check mode with `frontend/node_modules/.bin/prettier --check <exact Markdown paths>` from the repository root; the tool-managed runner's `format-markdown` log provides the write-mode evidence.

## One-time manual verification

None. Backend tests, component tests with the real router, and the configured browser check verify preference defaults and validation, timezone-derived statistics and pilot dates, UTC date filters, theme resolution, dark and light computed contrast, saved preference reloads, focus states, and desktop and narrow layouts. If the browser check cannot run, report the exact command and failure; do not claim visual verification.

## Acceptance criteria

1. The preference table stores one private theme and timezone row per user, defaults to `SYSTEM` and `UTC` without writing on read, cascades with account deletion and backup Replace, and preserves existing data and backup schemas. `preferences-api` and `preferences-contract-and-migration` verify this.
2. `GET /api/me/preferences` and `PUT /api/me/preferences` implement the exact defaults, validation, schemas, statuses, session preservation, and no-audit behavior, and generated OpenAPI and frontend types match with a clean repeat generation. `preferences-api` and `preferences-contract-and-migration` verify this.
3. Flight statistics, pilot and model statistics, and every `PilotResponse.lastFlightDate` derive their time buckets and dates from the caller's preferred timezone while UTC defaults stay unchanged, explicit `fromDate` and `toDate` filters stay UTC, and the calendar and flying-day grouping stay UTC. `timezone-statistics-api` verifies this.
4. Every authenticated role has a Preferences route and sidebar link, can load and save theme and timezone preferences, sees the specified states and focus behavior, and gets a theme that applies app-wide with preserved light colors and compliant dark contrast. `preferences-theme-component`, `theme-contrast-browser`, and `preferences-statistics-labels-component` verify this.
5. The listed specifications and architecture agree with the implemented behavior, the listed screenshot files exist and are cited, and backend tests, Checkstyle, OpenAPI generation, frontend typecheck, tests, production build, and the configured browser check pass; unrelated behavior remains unchanged.

## Optional: Specification changes

`backend/SPEC.md`, `docs/SPEC.md`, `frontend/SPEC.md`, and `docs/architecture.md` may change only for user preferences, theme, timezone-derived statistics and pilot dates, UTC date filters, preserved calendar UTC rules, and the related routes, controls, states, and presentation rules. Do not change unrelated product behavior, register search, global search, saved views, sorting, calendar behavior, or existing route statements beyond the additions described above.
