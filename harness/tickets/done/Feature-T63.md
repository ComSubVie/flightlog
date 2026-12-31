# Feature-T63. Add a SYNOP weather category to flight suggestions

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/DEV-GUIDELINES.md",
    "backend/SPEC.md",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupDocument.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportFlightApplier.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportTransferValidator.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupRelatedRecordMapper.java",
    "backend/src/main/java/com/flightlog/backend/flight/Flight.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightContext.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightRequest.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightResponse.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightWeatherBackfillService.java",
    "backend/src/main/java/com/flightlog/backend/flight/WeatherCategory.java",
    "backend/src/main/java/com/flightlog/backend/weather/GeosphereWeatherClient.java",
    "backend/src/main/java/com/flightlog/backend/weather/SynopWeatherClient.java",
    "backend/src/main/java/com/flightlog/backend/weather/SynopWeatherSuggestion.java",
    "backend/src/main/java/com/flightlog/backend/weather/WeatherController.java",
    "backend/src/main/java/com/flightlog/backend/weather/WeatherService.java",
    "backend/src/main/java/com/flightlog/backend/weather/WeatherSuggestionResponse.java",
    "backend/src/main/resources/db/migration/V13__add_flight_weather_category.sql",
    "backend/src/test/java/com/flightlog/backend/BackupExportApiTest.java",
    "backend/src/test/java/com/flightlog/backend/BackupMergeApiTest.java",
    "backend/src/test/java/com/flightlog/backend/DatabaseMigrationTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightContextApiTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightWeatherBackfillApiTest.java",
    "backend/src/test/java/com/flightlog/backend/GeosphereWeatherClientTest.java",
    "backend/src/test/java/com/flightlog/backend/RegisterSearchApiTest.java",
    "backend/src/test/java/com/flightlog/backend/RegisterSortingApiTest.java",
    "backend/src/test/java/com/flightlog/backend/SynopWeatherClientTest.java",
    "backend/src/test/java/com/flightlog/backend/WeatherSuggestionApiTest.java",
    "docs/SPEC.md",
    "docs/architecture.md",
    "docs/user-guide-content/admin.md",
    "docs/user-guide-content/pilot.md",
    "frontend/SPEC.md",
    "frontend/src/api/schema.d.ts",
    "frontend/src/api/schema.test.ts",
    "frontend/src/api/types.ts",
    "frontend/src/features/flights/flightCopy.test.ts",
    "frontend/src/features/flights/flightCopy.ts",
    "frontend/src/features/flights/weatherSuggestion.test.ts",
    "frontend/src/features/flights/weatherSuggestion.ts",
    "frontend/src/features/resources/ResourceDetailView.vue",
    "frontend/src/features/resources/ResourceEditor.vue",
    "frontend/src/features/resources/ResourceListView.test.ts",
    "frontend/src/features/resources/flightContext.test.ts",
    "frontend/src/features/resources/flightCorrection.test.ts",
    "frontend/src/services/flightlogApi.test.ts",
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

The suggestion from `klima-v2-10min` returns numeric weather measurements but no cloud description. Add one optional flight context field `weatherCategory` and derive a suggestion for it from the GeoSphere Austria `synop-v1-1h` hourly dataset using the total cloud cover code `N`, the present weather code `ww`, and the visibility code `VV`. The user can overwrite or clear the suggested category before saving. The suggestion stays a suggestion and never changes the free-text `weather` field.

### Source

Source: owner request in this session: "Is there any possibility to get 'amount of clouds' (sunny, cloudy, very cloudly, foggy, ...) information?" and "Create a separate follow-up ticket that should interpret N and ww values (and maybe VV - what is it?)"; the owner confirmed the proposed `weatherCategory` enum and mapping; baseline revision `8777d83780628b5bedaa9e5aad43b4091630c165` captured immediately before authoring this ticket.

## Scope and contract

- Prerequisite: Feature-T61 and Feature-T62. Feature-T61 added `klima-v2-10min` suggestions and the measurement fields. Feature-T62 added the ADMIN backfill service that constructs `FlightContext.Values`; this ticket updates that construction to preserve an existing `weatherCategory` without filling it. Do not change the backfill behavior or fill `weatherCategory` in this ticket.
- Add `WeatherCategory` in `backend/src/main/java/com/flightlog/backend/flight/WeatherCategory.java` with the exact enum values `SUNNY`, `CLOUDY`, `VERY_CLOUDY`, and `FOG`. Add the optional nullable flight context field `weatherCategory` after `sunDurationSeconds` and before `energyUsedWh` in `FlightRequest`, `FlightResponse`, `Flight` (column `weather_category varchar(16)`), backup flight details, and UI display. Its required validation message is `Weather category must be SUNNY, CLOUDY, VERY_CLOUDY, or FOG`. Its description is `Optional weather category: SUNNY, CLOUDY, VERY_CLOUDY, or FOG. Omission or null records no weather category; a correction replaces the stored value and omission or null clears it.` Numeric strings, booleans, and unknown names are rejected with `400`, no flight change, and no audit entry.
- Add `SynopWeatherClient` in `backend/src/main/java/com/flightlog/backend/weather/SynopWeatherClient.java` and its result type `SynopWeatherSuggestion` in `backend/src/main/java/com/flightlog/backend/weather/SynopWeatherSuggestion.java`. Use the existing `flightlog.weather.geosphere.base-url` and `flightlog.weather.geosphere.timeout-millis` settings, the Java `HttpClient`, the bounded 5-second request timeout, the no-retry rule, and the no-API-key rule.
- Load active SYNOP stations from `GET {base}/station/historical/synop-v1-1h/filter?is_active=true`. Read only the top-level `matching_stations[].id`, `.name`, `.lat`, and `.lon` entries; do not descend into nested `sub_stations`. Choose the nearest station by great-circle distance using the airfield latitude and longitude and accept only a station within 50 km inclusive. Cache a successful station list in memory for one hour and do not cache a failed load.
- Read SYNOP observations from `GET {base}/station/historical/synop-v1-1h?parameters=N,ww,VV&start=<UTC-hour>&end=<UTC-hour>&station_ids=<station-id>`. `<UTC-hour>` is the takeoff instant truncated down to the nearest whole UTC hour in `yyyy-MM-dd'T'HH:mm` text with no zone suffix. Choose the returned timestamp that equals that boundary and read `features[0].properties.parameters` from the first data element for `N`, `ww`, and `VV`. Treat a missing, non-numeric, fractional, or out-of-range value as missing. Accept whole-number `N` from 0 through 9, `ww` from 0 through 99, and `VV` from 0 through 99.
- Derive the category with this exact precedence. First, if `ww` is a valid code from 40 through 49 inclusive, set `FOG`. Otherwise, if `ww` is missing and valid `VV` decodes with the WMO SYNOP visibility code table to a visibility below 1,000 metres, set `FOG`; codes `00` through `09` represent this below-1,000-metre range, and every other valid `VV` code does not. Otherwise, if `N` is 0 through 2 set `SUNNY`, if `N` is 3 through 6 set `CLOUDY`, and if `N` is 7 through 8 set `VERY_CLOUDY`. Leave the category null for any other state, including `N` 9, a missing `N` without a fog signal, or a non-fog `ww` with low visibility.
- When a category is derived, return `weatherCategoryStationName` as the selected SYNOP station name and `weatherCategoryObservedAt` as the returned SYNOP timestamp. When no category is derived, both properties are null. A SYNOP provider failure, timeout, malformed response, missing station, or missing usable value returns these three values as null and does not turn an available numeric suggestion into an error. Make at most one SYNOP station-list request per hour and one SYNOP observation request per suggestion call.
- Extend `WeatherSuggestionResponse` with these three required nullable properties: `weatherCategory` (`string` enum, nullable), `weatherCategoryStationName` (`string`, nullable), and `weatherCategoryObservedAt` (`string`, `format: date-time`, nullable). The complete required property set is `available`, `stationName`, `observedAt`, `temperatureCelsius`, `windSpeedKmh`, `windGustKmh`, `windDirectionDegrees`, `airPressureHpa`, `humidityPercent`, `sunDurationSeconds`, `weatherCategory`, `weatherCategoryStationName`, and `weatherCategoryObservedAt`; every property is emitted, including explicit nulls. `available` is true when at least one of the seven numeric measurement values or `weatherCategory` is non-null, and false with every other property null when all of them are null. When only a category is available, `stationName` and `observedAt` stay null and the category source fields populate; when only numeric values are available, the category source fields stay null.
- Set exact descriptions on the new response properties: `weatherCategory` is `Derived weather category from the nearest active SYNOP station: FOG when ww is 40 through 49, or when ww is missing and decoded VV visibility is below 1000 metres; otherwise SUNNY for 0 through 2 cloud eighths, CLOUDY for 3 through 6, and VERY_CLOUDY for 7 through 8; null when no category is available.`; `weatherCategoryStationName` is `Name of the selected active SYNOP station that supplied weatherCategory, or null when weatherCategory is null.`; and `weatherCategoryObservedAt` is `SYNOP observation timestamp that supplied weatherCategory, or null when weatherCategory is null.` Update `available` to `True when at least one nearby active station provided a usable weather measurement or weather category; false when no suggestion is available, in which case every other property is null.` Keep `stationName` and `observedAt` descriptions from Feature-T61.
- Update the `WeatherController` operation description to ``Returns a weather, wind, air pressure, humidity, sun duration, and weather category suggestion for a read-only airfield. The backend selects the nearest active GeoSphere Austria klima-v2-10min station within 50 km of the airfield coordinates and reads the closest 10-minute observation at the takeoff time, and selects the nearest active GeoSphere Austria SYNOP station within 50 km of the airfield coordinates and reads the closest hourly observation at the takeoff time to derive a weather category. `ADMIN`, `PILOT`, and `VIEWER` callers may read it when they can read the airfield. Provider failures, missing stations, missing usable parameters, or malformed provider responses leave the affected values null; when no numeric value or category is available, `available` is false and every other property null. The user may overwrite every suggested value before saving.`` Keep the summary, operation ID, query parameters, statuses `200`, `400`, `401`, and `404`, no-`403`/`409`/`5xx`, roles, no-request-body, and read-only no-write rules from Feature-T52 and Feature-T61.
- Update `WeatherService` to call the klima suggestion lookup and the SYNOP category lookup for each `GET /api/weather/suggestion` request and combine their results into one `WeatherSuggestionResponse`. Keep every existing `GeosphereWeatherClient` measurement conversion, bounds, timeout, cache, and unavailable rule unchanged. Both provider lookups can fail independently without changing the endpoint status.
- Add Flyway migration `backend/src/main/resources/db/migration/V13__add_flight_weather_category.sql` with nullable column `weather_category varchar(16)`. It changes no existing flight data. Update `DatabaseMigrationTest`: the latest main migration count becomes `12` in both affected assertions, and the pre-migration flight retains every existing value with a null `weather_category`.
- Extend version-1 JSON backup flight details with the required nullable property `weatherCategory` after `sunDurationSeconds` and before `energyUsedWh`. New exports emit it with an explicit null when unset. Older version-1 backups that omit it are accepted as null; an explicit null clears a stored value on Merge; Merge and Replace validate the enum with the same rule as the API; invalid values fail preview and import with `400` and no writes. Update `BackupDocument`, `BackupRelatedRecordMapper`, `BackupImportTransferValidator`, and `BackupImportFlightApplier`; keep the flight-history CSV/XLSX transfer schema unchanged and exclude `weatherCategory` from it.
- Update `FlightContext` to parse, normalize, and validate `weatherCategory`, add its description and strict deserializer, and extend `FlightContextSchemaCustomizer` so `FlightRequest`, `FlightResponse`, `FlightRecord`, and `WeatherSuggestionResponse` expose `weatherCategory` as a nullable string enum with the four values plus a `null` enum member. `FlightRequest.weatherCategory` stays optional; `FlightResponse.weatherCategory`, `FlightRecord.weatherCategory`, and `WeatherSuggestionResponse.weatherCategory` stay required. Do not change the `purpose` enum behavior.
- Update the exact `FlightResponse` property-set expectations in `backend/src/test/java/com/flightlog/backend/RegisterSearchApiTest.java`: add `weatherCategory` to its `FLIGHT_PROPERTIES` set at the register-search response row `registerSearchApiFlightSearchMatchesFieldsHiddenAirfieldAndCombinesFilters` and at the generated `FlightResponse` schema in `registerSearchOpenApiContractDocumentsExactSearchParameters`, keeping every other assertion unchanged.
- Regenerate the ignored `contracts/openapi.yaml` with `./gradlew generateOpenApi` and review the new `weatherCategory` schema, the three new `WeatherSuggestionResponse` properties, the updated operation description, the new `FlightRequest` optional property, and the new `FlightResponse` and `FlightRecord` required properties. Regenerate the tracked `frontend/src/api/schema.d.ts` with `npm run api:types` and confirm a repeat run leaves it unchanged. Do not hand-edit either generated file.
- Frontend behavior: `weatherSuggestion.ts` adds `weatherCategory` to its draft type and `applyWeatherSuggestion`. On an `available: true` response, replace all eight suggested fields (the seven measurements plus `weatherCategory`) and clear each field when its suggested value is null; leave `weather` and every other draft field unchanged. Use `stationName` for the suggestion message when present, otherwise use `weatherCategoryStationName`, in the existing message `Weather suggestion from <station>. You can edit the values before saving.` Keep the pending, stale-response, missing-input, unavailable, failure, and focus behavior unchanged. `flightCopy.ts` copies `weatherCategory`.
- UI: add a select with exact label `Weather category` after `Sun duration (seconds)` and before the `Use weather suggestion` button in the flight creation form and the **Edit flight** dialog. Its options are `Not recorded` (empty value and null on submit), `Sunny`, `Cloudy`, `Very cloudy`, and `Fog` mapping to `SUNNY`, `CLOUDY`, `VERY_CLOUDY`, and `FOG`. Add one flight detail cell after `Sun duration` and before `Energy used` with label `Weather category` that shows `Sunny`, `Cloudy`, `Very cloudy`, or `Fog`, or `—` for null. Keep every existing label, control order, role rule, and browser capture definition unchanged.
- Update `docs/SPEC.md` in the paragraphs beginning `A flight records one actual pilot`, `A flight form can request an optional weather and wind suggestion`, and `Version-1 flight records include required nullable context properties`; update `backend/SPEC.md` in the paragraphs beginning ``- `POST /api/flights` records a flight``, ``- `GET /api/flights` and `GET /api/flights/{id}` ``, `- FlightRequest requires`, `- Flight context validation is shared`, ``- `GET /api/weather/suggestion` ``, ``- `GeosphereWeatherClient` calls``, and `- The top-level object contains`; update `frontend/SPEC.md` in the paragraphs beginning `- Version-1 flight backup records always include`, `- Flight creation and the **Edit flight** dialog show optional context controls`, `- Flight creation and the **Edit flight** dialog include one visible button`, and ``On `/flights/:id` ``. Change every `twelve` context-field count to `thirteen` and add the `weatherCategory` field and SYNOP mapping. Update `docs/architecture.md` to add the GeoSphere Austria SYNOP hourly station and cloud/weather observation role while keeping the existing OpenStreetMap, Google Fonts, klima-v2-10min, website-link, MA-DB, and external-service statements true. Update the context-field list in `docs/user-guide-content/admin.md` step 2 and `docs/user-guide-content/pilot.md` to add `Weather category`, and keep all guide capture definitions and other guide text unchanged. Update the flight-row field bullet beginning `Flight rows preserve` in `backend/DEV-GUIDELINES.md` to list the thirteen context properties.
- Do not fill `weatherCategory` in the Feature-T62 backfill action, do not change the free-text `weather` field, do not add a background job, and do not change the flight-history CSV/XLSX transfer schema, backup format version, existing flight rules, dependencies, credentials, or deployment files.
- Prerequisites: Feature-T61 and Feature-T62. Owner implementation order (2026-12-30): this ticket follows Feature-T61 and Feature-T62, adds migration V13, and precedes Feature-T59 and Feature-T60.
- Product-owner decision, 2026-12-31: the owner resolved the open decision in `harness/runs/Feature-T63-20261231-0058/human-acceptance.md`. Part B row 1 records decision `A`, the option "Refine the ticket to add `backend/src/test/java/com/flightlog/backend/RegisterSearchApiTest.java` to `Execution profile.paths` and its `weather-category-openapi` test list and add `weatherCategory` to its `FLIGHT_PROPERTIES` set, keeping every other assertion unchanged", and Part D marks "Decisions given, continue." The human record states the human `Markus Schabel` and the date/time `20261231-1330 CET`. The owner wrote in chat: "Decisions given, please continue. In case it is necessary I also authorize any WIP checkpoints." This refinement adds that exact test path to `Execution profile.paths`, because it sits under the built-in `backend/src/` scope and needs no new allowance, and updates its exact `FlightResponse` property-set expectations to include `weatherCategory`. Every other requirement, acceptance criterion, allowance, section, and check stays unchanged.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T63.md`
- `harness/tickets/done/Feature-T63.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/DEV-GUIDELINES.md`
- `backend/SPEC.md`
- `docs/SPEC.md`
- `docs/architecture.md`
- `docs/user-guide-content/admin.md`
- `docs/user-guide-content/pilot.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`

The backend and frontend source and test paths are covered by the built-in `backend/src/` and `frontend/src/` allowances. The listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `synop-weather-client` in `backend/src/test/java/com/flightlog/backend/SynopWeatherClientTest.java`: start a local HTTP stub and assert the exact station-filter URL `/station/historical/synop-v1-1h/filter?is_active=true` and observation URL with `parameters=N,ww,VV`, the truncated hourly UTC start and end, and the station ID. Assert top-level `matching_stations` selection ignores nested `sub_stations`, inclusive 50 km nearest-station selection, one-hour caching, no caching of a failed load, the 5-second timeout, non-200 and malformed JSON producing no category, no retry, and no live network request. Assert every mapping case: `ww` 40 through 49 gives `FOG`; missing `ww` with `VV` codes `00` through `09` gives `FOG`; a non-fog `ww` with a low `VV` code does not give `FOG`; `N` 0 through 2 gives `SUNNY`; `N` 3 through 6 gives `CLOUDY`; `N` 7 through 8 gives `VERY_CLOUDY`; `N` 9 without a fog signal gives no category; missing, null, fractional, and out-of-range codes are treated as missing; and the station name and observed timestamp are returned only when a category is derived.
- `weather-category-api` in `backend/src/test/java/com/flightlog/backend/WeatherSuggestionApiTest.java`: assert the exact thirteen `WeatherSuggestionResponse` properties, required set, nullable set, types, formats, enum values including `null`, and descriptions in the generated OpenAPI, plus the exact operation summary and description. Assert `ADMIN`, `PILOT`, and `VIEWER` can call the endpoint and keep the existing `400`, `401`, `404`, no-`403`, no-`409`, no-`5xx`, no-request-body, and no-write rules. Assert a numeric suggestion with no SYNOP category keeps its numeric values and returns null category source fields; a category-only suggestion returns `available: true` with null `stationName` and `observedAt` and populated category fields; an unavailable SYNOP lookup leaves numeric suggestions available; and all-null lookup returns `available: false` with every other property null.
- `weather-category-fields-api` in `backend/src/test/java/com/flightlog/backend/FlightContextApiTest.java`: create flights with each category, read and correct them, clear the category with null or omission, assert explicit nulls in every `FlightResponse`, and reject every invalid or unknown category with `400`, no flight change, and no audit entry. Assert `ADMIN` and a current manager can create and correct, an unmanaged `PILOT` and `VIEWER` get `403`, and unauthenticated callers get `401`. Keep the existing audit-action assertions passing.
- `weather-category-openapi` in `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java`, `backend/src/test/java/com/flightlog/backend/RegisterSortingApiTest.java`, and `backend/src/test/java/com/flightlog/backend/RegisterSearchApiTest.java`: update the exact `FlightRequest`, `FlightResponse`, `FlightRecord`, `WeatherSuggestionResponse`, and paginated flight row property sets and nullable-field tables. Update the exact `FlightResponse` property set in `backend/src/test/java/com/flightlog/backend/RegisterSearchApiTest.java` (`FLIGHT_PROPERTIES` at the register-search response row `registerSearchApiFlightSearchMatchesFieldsHiddenAirfieldAndCombinesFilters` and at the generated `FlightResponse` schema in `registerSearchOpenApiContractDocumentsExactSearchParameters`) to include `weatherCategory`, keeping every other assertion unchanged. Assert every response schema lists `weatherCategory` as required and nullable, every request schema lists it as optional and nullable, the four enum values plus `null` appear in every `weatherCategory` schema, and the generated types and descriptions match the contract. Keep the existing route inventories and unrelated contract assertions unchanged.
- `weather-category-backup` in `backend/src/test/java/com/flightlog/backend/BackupExportApiTest.java` and `backend/src/test/java/com/flightlog/backend/BackupMergeApiTest.java`: update the exact flight field set and explicit nulls on export, round-trip every category through Merge and Replace, clear it on explicit null, accept an older version-1 flight record that omits it, reject an invalid category with `400` and no writes, and preserve unrelated flights, comments, and audits.
- `weather-category-migration` in `backend/src/test/java/com/flightlog/backend/DatabaseMigrationTest.java`: update the latest main migration count to `12` in both affected assertions and assert that the pre-migration flight keeps its values and has a null `weather_category`.
- `weather-category-backfill-preservation` in `backend/src/test/java/com/flightlog/backend/FlightWeatherBackfillApiTest.java`: assert the Feature-T62 backfill preserves an existing `weatherCategory`, leaves it null when it was null while filling a missing measurement, and never writes a category.
- `weather-category-frontend` in `frontend/src/features/flights/weatherSuggestion.test.ts`, `frontend/src/features/flights/flightCopy.test.ts`, `frontend/src/features/resources/flightContext.test.ts`, `frontend/src/features/resources/flightCorrection.test.ts`, `frontend/src/features/resources/ResourceListView.test.ts`, `frontend/src/services/flightlogApi.test.ts`, and `frontend/src/api/schema.test.ts`: assert the `Weather category` select and its five options appear in the creation form and edit dialog, saving sends the enum value or null, and the detail cell shows the human label or `—`. Assert the suggestion fills `weatherCategory`, clears it when the suggestion is null, and uses `weatherCategoryStationName` in the message when `stationName` is null. Assert flight copy includes the category. Assert generated types, enum values, property sets, required/nullable sets, and descriptions; a repeat `npm run api:types` must leave the tracked declaration unchanged.
- `weather-category-browser` in `frontend/tools/browser-check.mjs`: update the `flight-weather-suggestion-admin` scenario to fulfill a response with `weatherCategory`, assert the select changes to the suggested category, the user can overwrite it before saving exactly one `POST /api/flights` with the edited category, and unavailable and failed responses leave the draft unchanged. Assert the browser never calls the GeoSphere host directly. Keep every existing scenario passing, and add or retain a small development-only opt-in to run only this ticket's named scenario(s) after required setup; the required profile check remains the unmodified full `npm run browser-check` command and a narrowed run is only a development diagnostic.
- `weather-category-documentation-review`: update the specification, architecture, guide, and developer-guideline paragraphs listed in Scope and contract. Search `docs/`, `backend/SPEC.md`, and `frontend/SPEC.md` for `TAWES`, `twelve`, and `weatherCategory` statements, confirm no stale references remain, and record the exact search commands and results in the handoff. Record any stale statement outside the named files as follow-up work instead of editing it.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Backend API annotation changes and generated contract: from `backend/`, run `./gradlew generateOpenApi` and review the ignored `contracts/openapi.yaml`; do not commit it. Run this before the frontend tests because `frontend/src/api/schema.test.ts` reads that generated contract. From `frontend/`, run `npm run api:types`, review the tracked `frontend/src/api/schema.d.ts` diff, and confirm a repeat run leaves it unchanged.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- Profile checks: the execution profile lists `./gradlew generateOpenApi`, `npm run api:types`, and `npm run browser-check`; the runner adds the automatic backend test/Checkstyle and frontend typecheck/test/build checks. Confirm every changed path stays inside the execution profile paths.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`. The Evaluator reruns read-only Prettier check mode with `frontend/node_modules/.bin/prettier --check <exact Markdown paths>` from the repository root; the tool-managed runner's `format-markdown` log provides the write-mode evidence.

## One-time manual verification

None. The SYNOP client is tested against a local stub that reproduces the documented hourly endpoints and response shapes; no live provider request is required.

## Acceptance criteria

1. `GET /api/weather/suggestion` returns the thirteen required nullable `WeatherSuggestionResponse` properties, derives `weatherCategory` from SYNOP `N`, `ww`, and `VV` with the exact precedence and code rules, populates the category source fields only with a category, and keeps the existing roles, statuses, no-write rule, and numeric suggestion behavior. `synop-weather-client` and `weather-category-api` verify this.
2. `FlightRequest`, `FlightResponse`, `FlightRecord`, and backup flight details expose `weatherCategory` with the exact enum, required/optional rules, null/clear semantics, and migrated nullable column; invalid values return `400` atomically. `weather-category-fields-api`, `weather-category-backup`, and `weather-category-migration` verify this.
3. Generated OpenAPI and tracked frontend types match the new enum, properties, operation description, and schema rules, and repeat generation is unchanged. `weather-category-openapi` and the updated `frontend/src/api/schema.test.ts` verify this.
4. The creation form, edit dialog, detail view, copy action, and suggestion filling handle `Weather category` with the stated labels, options, human labels, null state, overwrite behavior, and message fallback. `weather-category-frontend` and `weather-category-browser` verify this.
5. The Feature-T62 backfill preserves `weatherCategory` and does not fill it, and the specifications, architecture document, guide files, and developer guideline are consistent with the Markdown checks passing. `weather-category-backfill-preservation`, `weather-category-documentation-review`, and the Markdown checks verify this.
6. No other flight behavior, transfer format, backup version, dependency, credential, deployment file, or external-service statement changes.

## Optional: Specification changes

`docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `docs/architecture.md`, `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `backend/DEV-GUIDELINES.md` may change only for the SYNOP weather category, the `weatherCategory` flight field, the suggestion response and operation description, the backup and migration contract, and the edited guide and architecture statements described in Scope and contract. Keep all other statements consistent and do not change unrelated product behavior, authorization rules, transfer formats, or flight validation rules.
