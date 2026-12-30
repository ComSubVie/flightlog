# Feature-T61. Use klima-v2-10min weather data and add pressure, humidity, and sun duration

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
    "backend/src/main/java/com/flightlog/backend/weather/GeosphereWeatherClient.java",
    "backend/src/main/java/com/flightlog/backend/weather/WeatherController.java",
    "backend/src/main/java/com/flightlog/backend/weather/WeatherSuggestionResponse.java",
    "backend/src/main/resources/db/migration/V12__add_flight_weather_measurement_fields.sql",
    "backend/src/test/java/com/flightlog/backend/BackupExportApiTest.java",
    "backend/src/test/java/com/flightlog/backend/BackupMergeApiTest.java",
    "backend/src/test/java/com/flightlog/backend/DatabaseMigrationTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightContextApiTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java",
    "backend/src/test/java/com/flightlog/backend/GeosphereWeatherClientTest.java",
    "backend/src/test/java/com/flightlog/backend/RegisterSearchApiTest.java",
    "backend/src/test/java/com/flightlog/backend/RegisterSortingApiTest.java",
    "backend/src/test/java/com/flightlog/backend/WeatherSuggestionApiTest.java",
    "docs/SPEC.md",
    "docs/architecture.md",
    "docs/user-guide-content/admin.md",
    "docs/user-guide-content/pilot.md",
    "frontend/SPEC.md",
    "frontend/src/api/schema.d.ts",
    "frontend/src/api/schema.test.ts",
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

The flight weather suggestion currently reads the GeoSphere Austria `tawes-v1-10min` dataset. That dataset has 285 active stations and historical observations only from `2026-09-29` onward, so older flights receive no suggestion. The suggestion also returns only temperature, wind speed, wind gust, and wind direction. Switch the suggestion provider to the `klima-v2-10min` dataset for its 482 active stations and historical coverage from `1992-05-20`, and add air pressure, humidity, and sun duration to the suggestion and to optional flight context fields. Leave the free-text `weather` field unchanged.

### Source

Source: owner requests in this session: "Feature-T52 added flight weather suggestions from GeoSphere Austria. Can you create a new ticket to apply these suggestions to legacy flights?"; "Update the weather information to also include Air Pressure (P), Humidity (RF) and Sun Duration (SO) from the API"; "Please convert the current suggestion code to also use the klima-v2-10min endpoint instead of tawes"; baseline revision `1ef0363b7f3e4b1ec2cba812aca77c20f147b6c3` captured immediately before authoring this ticket.

## Scope and contract

- Owner decisions: use `klima-v2-10min` as the only weather observation source and remove all TAWES requests and TAWES documentation. Accept non-null numeric provider values regardless of their quality flag. Use `airPressureHpa` in hPa bounded 0 through 1500 inclusive, `humidityPercent` in percent bounded 0 through 100 inclusive, and `sunDurationSeconds` in whole seconds bounded 0 through 600 inclusive. No TAWES fallback is added.
- `GeosphereWeatherClient` keeps the existing `flightlog.weather.geosphere.base-url` (default `https://dataset.api.hub.geosphere.at/v1`) and `flightlog.weather.geosphere.timeout-millis` (default `5000`) settings, the Java `HttpClient`, the 5-second bounded request timeout, the no-retry rule, and the no-API-key rule. Remove every TAWES request path.
- Load active stations from `GET {base}/station/historical/klima-v2-10min/filter?is_active=true`. Read only the top-level `matching_stations[].id`, `.name`, `.lat`, and `.lon` entries; do not descend into nested `sub_stations`. Choose the nearest station by great-circle distance using the airfield latitude and longitude and accept only a station within 50 km inclusive. Cache a successful station list in memory for one hour and do not cache a failed load.
- Read observations from `GET {base}/station/historical/klima-v2-10min?parameters=tl,ff,dd,ffx,p,rf,so&start=<UTC-minute>&end=<UTC-minute>&station_ids=<station-id>`. `<UTC-minute>` is the takeoff instant truncated down to the nearest 10-minute UTC boundary in `yyyy-MM-dd'T'HH:mm` text with no zone suffix. Choose the returned timestamp that equals that boundary and read `features[0].properties.parameters` from the first data element: `tl` for temperature, `ff` for wind speed, `dd` for wind direction, `ffx` for wind gust, `p` for air pressure, `rf` for humidity, and `so` for sun duration. A null or absent parameter becomes a null suggestion field. Ignore `*_flag` parameters and accept every non-null numeric value regardless of quality flag.
- Convert provider values as follows: `tl` stays in degrees Celsius and rounds half up to one decimal place; `ff` and `ffx` convert from m/s to km/h by multiplying by 3.6 and round half up to one decimal place; `dd` rounds half up to the nearest whole degree and normalizes to 0 through 359; `p` stays in hPa and rounds half up to one decimal place; `rf` stays in percent and rounds half up to one decimal place; `so` stays in seconds and rounds half up to the nearest whole second. Treat a rounded `p` outside 0 through 1500, `rf` outside 0 through 100, or `so` outside 0 through 600 as null, matching a missing parameter.
- `WeatherSuggestionResponse` adds these required nullable properties: `airPressureHpa` (`number`), `humidityPercent` (`number`), and `sunDurationSeconds` (`integer`, `format: int32`). The complete required property set is `available`, `stationName`, `observedAt`, `temperatureCelsius`, `windSpeedKmh`, `windGustKmh`, `windDirectionDegrees`, `airPressureHpa`, `humidityPercent`, and `sunDurationSeconds`; every property is emitted, including explicit nulls. `available` is true when at least one of the seven mapped measurement values is non-null, and false with every other property null when the provider is unavailable, no active station is within 50 km, the observation has no usable parameter, or the response is malformed. A provider timeout or HTTP error returns the same `200` unavailable response instead of an error. The response adds no station ID, raw response, provider error text, or coordinates.
- Set exact generated descriptions for `WeatherSuggestionResponse`: `stationName` is `Name of the selected active klima-v2-10min station, or null when no numeric weather measurement is available.`; `observedAt` is `Observation timestamp of the klima-v2-10min measurement returned by the provider, or null when no numeric weather measurement is available.`; `airPressureHpa` is `Air pressure in hPa rounded half up to one decimal place, or null when the provider has no value or no suggestion is available.`; `humidityPercent` is `Relative humidity in percent rounded half up to one decimal place, or null when the provider has no value or no suggestion is available.`; and `sunDurationSeconds` is `Sunshine duration in whole seconds rounded half up, or null when the provider has no value or no suggestion is available.` Keep the existing `available`, `temperatureCelsius`, `windSpeedKmh`, `windGustKmh`, and `windDirectionDegrees` descriptions unchanged.
- Change the `WeatherController` operation summary to `Suggest flight weather from a nearby station` and its description to ``Returns a weather, wind, air pressure, humidity, and sun duration suggestion for a read-only airfield. The backend selects the nearest active GeoSphere Austria klima-v2-10min station within 50 km of the airfield coordinates and reads the closest 10-minute observation at the takeoff time. `ADMIN`, `PILOT`, and `VIEWER` callers may read it when they can read the airfield. A provider failure, missing station, missing usable parameters, or malformed provider response returns `200` with `available` false and every other property null. The user may overwrite every suggested value before saving.`` Keep the operation statuses `200`, `400`, `401`, and `404`, the no-`403`/`409`/`5xx` rule, the roles, the query parameters, the no-request-body rule, and the read-only no-write behavior.
- Add three optional nullable flight context fields between `windDirectionDegrees` and `energyUsedWh`, in this order, in requests, responses, backup records, and UI display: `airPressureHpa` (exact decimal JSON number from 0 through 1500 inclusive), `humidityPercent` (exact decimal JSON number from 0 through 100 inclusive), and `sunDurationSeconds` (whole JSON integer from 0 through 600 inclusive, `format: int32`). Numeric strings, booleans, and fractional numbers for the integer field are rejected. Decimal scale is preserved in storage and responses. Omission or null records null, and a correction replaces or clears the value like the existing context fields. Invalid values return `400` with field errors, change no flight, and record no audit entry.
- Add the three fields to `FlightContext` parsing, validation, descriptions, and text helpers; `Flight` storage; `FlightRequest`; and `FlightResponse`. Their exact validation messages are `Air pressure must be from 0 through 1500 hPa`, `Humidity must be from 0 through 100 percent`, and `Sun duration must be from 0 through 600 seconds`. Their generated descriptions state the unit, bounds, exact decimal or integer rule, rejection of numeric strings, and the omission/null clear rule.
- Update the exact `FlightResponse` property-set expectations in `backend/src/test/java/com/flightlog/backend/RegisterSearchApiTest.java`: add `airPressureHpa`, `humidityPercent`, and `sunDurationSeconds` to its `FLIGHT_PROPERTIES` set at the register-search response row `registerSearchApiFlightSearchMatchesFieldsHiddenAirfieldAndCombinesFilters` and at the generated `FlightResponse` schema in `registerSearchOpenApiContractDocumentsExactSearchParameters`, keeping every other assertion unchanged.
- Add Flyway migration `backend/src/main/resources/db/migration/V12__add_flight_weather_measurement_fields.sql` with nullable columns `air_pressure_hpa text`, `humidity_percent text`, and `sun_duration_seconds integer`. It changes no existing flight data. Update `DatabaseMigrationTest`: the latest main migration count becomes `11` in both affected assertions, and the pre-migration flight retains every existing value with null values in all three new columns.
- Extend version-1 JSON backup flight details with the three required nullable properties in the same order after `windDirectionDegrees`. New exports emit every property with explicit nulls. Older version-1 backups that omit them are accepted as null; an explicit null clears a stored value on Merge; Merge and Replace validate and store them with the same bounds and exact decimal preservation as the API; invalid values fail preview and import with `400` and no writes. Update `BackupDocument`, `BackupRelatedRecordMapper`, `BackupImportTransferValidator`, and `BackupImportFlightApplier`; keep the flight-history CSV/XLSX transfer schema unchanged and exclude these fields from it.
- Regenerate the ignored `contracts/openapi.yaml` with `./gradlew generateOpenApi` and review it for the new operation description, the ten `WeatherSuggestionResponse` properties, the new `FlightRequest` optional nullable properties, the new `FlightResponse` and `FlightRecord` required nullable properties, their limits, formats, and descriptions. Regenerate the tracked `frontend/src/api/schema.d.ts` with `npm run api:types` and confirm a repeat run leaves it unchanged. Do not hand-edit either generated file.
- Frontend behavior: `weatherSuggestion.ts` adds `airPressureHpa`, `humidityPercent`, and `sunDurationSeconds` to its draft type and `applyWeatherSuggestion`. On an `available: true` response, replace all seven measurement fields and clear each field when its suggestion value is null; leave `weather` and every other draft field unchanged. Keep the pending, stale-response, missing-input, unavailable, failure, focus, and message behavior unchanged. `flightCopy.ts` copies all three new fields.
- UI: add inputs in the flight creation form and the **Edit flight** dialog after `Wind direction (°)` and before the `Use weather suggestion` button with exact labels `Air pressure (hPa)`, `Humidity (%)`, and `Sun duration (seconds)`. Use numeric inputs with inclusive bounds `0` to `1500` with `step="any"`, `0` to `100` with `step="any"`, and `0` to `600` with `step="1"`. Blank input submits null. Add flight detail cells after `Wind direction` and before `Energy used` with labels `Air pressure`, `Humidity`, and `Sun duration` and values `<value> hPa`, `<value> %`, and `<value> s`; show `—` for null and show `0 s` for a stored zero. Keep every existing label, control order, role rule, and browser capture definition unchanged.
- Update `docs/SPEC.md` in the paragraphs beginning `A flight records one actual pilot`, `A flight form can request an optional weather and wind suggestion`, and `Version-1 flight records include required nullable context properties`; update `backend/SPEC.md` in the paragraphs beginning ``- `POST /api/flights` records a flight``, ``- `GET /api/flights` and `GET /api/flights/{id}` ``, `- FlightRequest requires`, `- Flight context validation is shared`, ``- `GET /api/weather/suggestion` ``, ``- `GeosphereWeatherClient` calls``, and `- The top-level object contains`; update `frontend/SPEC.md` in the paragraphs beginning `- Version-1 flight backup records always include`, `- Flight creation and the **Edit flight** dialog show optional context controls`, `- Flight creation and the **Edit flight** dialog include one visible button`, and ``On `/flights/:id` ``. Change every `nine` context-field count to `twelve` and include the three new fields in every list. Update `docs/architecture.md` to replace every `TAWES` reference with `klima-v2-10min` weather station and observation wording while keeping the existing OpenStreetMap, Google Fonts, website-link, MA-DB, and external-service statements true. Update the context-field list in `docs/user-guide-content/admin.md` step 2 and `docs/user-guide-content/pilot.md` to add the three new labels, and keep all guide capture definitions and other guide text unchanged. Update the flight-row field bullet beginning `Flight rows preserve` in `backend/DEV-GUIDELINES.md` to list the twelve context properties.
- No flight history CSV/XLSX transfer schema change, backup format version change, database backfill, automatic weather save, new dependency, credential, deployment file, or provider key is part of this ticket. Do not change flight create, correction, overlap, airfield-visibility, pilot-management, battery, response, or audit rules beyond the three new optional context fields and the provider dataset switch.
- Prerequisites: None.
- Owner implementation order (2026-12-30): this ticket follows Feature-T57 and Feature-T58 and precedes Feature-T62, Feature-T63, Feature-T59, and Feature-T60. It adds migration V12.
- Product-owner decision, 2026-12-30: the owner resolved the open decision in `harness/runs/Feature-T61-20261230-2057/human-acceptance.md` (readers resolve the same run-folder basename under `harness/archive/runs/` when the active path is absent). Part B row 1 records decision `A`, the option "Refine the ticket to add `backend/src/test/java/com/flightlog/backend/RegisterSearchApiTest.java` to `Execution profile.paths` and add the three new field names to its `FLIGHT_PROPERTIES` set, keeping every other assertion unchanged", and Part D marks "Decisions given, continue." The human record states the human `Markus Schabel` and the date/time `20261230-2146 CET`. The owner wrote in chat: "Decisions given, please continue. In case it is necessary I also authorize any WIP checkpoints." This refinement adds that exact test path to `Execution profile.paths`, because it sits under the built-in `backend/src/` scope and needs no new allowance, and updates its exact `FlightResponse` property-set expectations to include `airPressureHpa`, `humidityPercent`, and `sunDurationSeconds`. Every other requirement, acceptance criterion, allowance, section, and check stays unchanged.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T61.md`
- `harness/tickets/done/Feature-T61.md`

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

- `weather-klima-client` in `backend/src/test/java/com/flightlog/backend/GeosphereWeatherClientTest.java`: start a local HTTP stub and assert the exact station-filter URL `/station/historical/klima-v2-10min/filter?is_active=true` and observation URL with `parameters=tl,ff,dd,ffx,p,rf,so`, the truncated 10-minute UTC start and end, and the station ID. Assert top-level `matching_stations` selection ignores nested `sub_stations`, nearest-station selection, the inclusive 50 km boundary and the next station just beyond it, one-hour station caching, no caching of a failed load, the 5-second timeout, non-200 and malformed JSON returning unavailable, null parameter handling, quality-flag values ignored, m/s to km/h conversion and half-up rounding, temperature, pressure, and humidity one-decimal rounding, sun-duration whole-second rounding, wind-direction rounding and 0/359 normalization, out-of-range new values treated as null, no retry loop, and no request to any TAWES URL. No live network request may occur.
- `weather-suggestion-api` in `backend/src/test/java/com/flightlog/backend/WeatherSuggestionApiTest.java`: assert the exact `WeatherSuggestionResponse` properties, required set, nullable set, types, formats, and descriptions in the generated OpenAPI and the exact operation summary and description. Assert `ADMIN`, `PILOT`, and `VIEWER` can call the endpoint, `400` for missing, non-numeric, non-positive, or invalid `airfieldId` and `takeoffAt`, `401` unauthenticated, and `404` for unknown and unreadable airfields. Assert `available: false` with every other property null for provider failure, timeout, HTTP error, malformed response, no station, or no usable parameters; assert a successful suggestion writes no row, audit, or token and returns no station ID or raw provider data. Keep the exact documented response set `200`, `400`, `401`, and `404` with no `403`, `409`, or `5xx`.
- `weather-fields-api` in `backend/src/test/java/com/flightlog/backend/FlightContextApiTest.java`: create flights with all three new fields, read them back, correct and clear each field, and assert explicit nulls in every `FlightResponse`. Assert rejected values for air pressure below 0 or above 1500, humidity below 0 or above 100, sun duration below 0 or above 600, fractional or string sun duration, and numeric strings for decimal fields; assert `400`, no row change, no audit entry, and an intact control flight. Assert exact decimal scale preservation through create and correction. Keep existing roles, audit actions, and other context-field assertions passing.
- `weather-fields-openapi` in `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java`, `backend/src/test/java/com/flightlog/backend/RegisterSortingApiTest.java`, and `backend/src/test/java/com/flightlog/backend/RegisterSearchApiTest.java`: update the exact `FlightRequest`, `FlightResponse`, `FlightRecord`, and paginated flight row property sets and nullable-field tables with the three new fields. In `backend/src/test/java/com/flightlog/backend/RegisterSearchApiTest.java`, update `FLIGHT_PROPERTIES` at the register-search response row `registerSearchApiFlightSearchMatchesFieldsHiddenAirfieldAndCombinesFilters` and at the generated `FlightResponse` schema in `registerSearchOpenApiContractDocumentsExactSearchParameters` to include `airPressureHpa`, `humidityPercent`, and `sunDurationSeconds`, keeping every other assertion unchanged. Assert every `FlightResponse` and `FlightRecord` property is required and nullable while every `FlightRequest` property is optional and nullable. Assert the generated types, bounds, formats, and descriptions for `airPressureHpa`, `humidityPercent`, and `sunDurationSeconds`. Keep the existing route inventories and unrelated contract assertions unchanged.
- `weather-fields-backup` in `backend/src/test/java/com/flightlog/backend/BackupExportApiTest.java` and `backend/src/test/java/com/flightlog/backend/BackupMergeApiTest.java`: update the exact flight field set and explicit nulls on export. Add round-trip cases for every new field through Merge and Replace, clear on explicit null, accept an older version-1 flight record that omits them, reject an invalid value with `400` and no writes, and preserve unrelated flights, comments, and audits. Keep the existing flight-history CSV/XLSX format assertions unchanged.
- `weather-fields-migration` in `backend/src/test/java/com/flightlog/backend/DatabaseMigrationTest.java`: update the latest main migration count to `11` in both affected assertions. The pre-migration fixture flight must retain its values, relationships, comments, and audits after all migrations, and every new flight weather column must be nullable with null values for that existing row.
- `weather-fields-frontend` in `frontend/src/features/flights/weatherSuggestion.test.ts`, `frontend/src/features/flights/flightCopy.test.ts`, `frontend/src/features/resources/flightContext.test.ts`, `frontend/src/features/resources/flightCorrection.test.ts`, `frontend/src/features/resources/ResourceListView.test.ts`, `frontend/src/services/flightlogApi.test.ts`, and `frontend/src/api/schema.test.ts`: assert the three new labels and inputs appear in the creation form and edit dialog with their bounds, assert saving sends the entered values and null for blanks, assert the suggestion fills all seven measurement fields, clears null suggestion fields, leaves `weather` and all other fields unchanged, and leaves focus on the button. Assert the detail grid shows `Air pressure`, `Humidity`, and `Sun duration` with the stated units, `—` for null, and `0 s` for zero. Assert flight copy includes the three fields. Assert the generated schema types, property sets, required/nullable sets, and descriptions. The schema repeat check must leave the tracked declaration unchanged.
- `weather-fields-browser` in `frontend/tools/browser-check.mjs`: update the `flight-weather-suggestion-admin` scenario to fulfill the new seven-field suggestion, assert the three new fields fill, `weather` remains unchanged, a new suggested value can be overwritten before saving exactly one `POST /api/flights` with the overwritten value, and unavailable and failed responses leave all seven fields unchanged. Assert the browser never calls the GeoSphere host directly. Keep every existing scenario passing, and add or retain a small development-only opt-in to run only this ticket's named scenario(s) after required setup; the required profile check remains the unmodified full `npm run browser-check` command and a narrowed run is only a development diagnostic.
- `weather-fields-documentation-review`: update the specification, architecture, guide, and developer-guideline paragraphs listed in Scope and contract. Search `docs/`, `backend/SPEC.md`, `frontend/SPEC.md`, `frontend/src`, and `frontend/tools` for `TAWES` and `tawes`, confirm no active TAWES reference remains, and record the exact search commands and results in the handoff. Record any stale statement outside the named files as follow-up work instead of editing it.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Backend API annotation changes and generated contract: from `backend/`, run `./gradlew generateOpenApi` and review the ignored `contracts/openapi.yaml`; do not commit it. Run this before the frontend tests because `frontend/src/api/schema.test.ts` reads that generated contract. From `frontend/`, run `npm run api:types`, review the tracked `frontend/src/api/schema.d.ts` diff, and confirm a repeat run leaves it unchanged.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- Profile checks: the execution profile lists `./gradlew generateOpenApi`, `npm run api:types`, and `npm run browser-check`; the runner adds the automatic backend test/Checkstyle and frontend typecheck/test/build checks. Confirm every changed path stays inside the execution profile paths.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`. The Evaluator reruns read-only Prettier check mode with `frontend/node_modules/.bin/prettier --check <exact Markdown paths>` from the repository root; the tool-managed runner's `format-markdown` log provides the write-mode evidence.

## One-time manual verification

None. The provider client is tested against a local stub that reproduces the documented klima-v2-10min endpoints and response shapes; no live provider request is required.

## Acceptance criteria

1. `GET /api/weather/suggestion` returns the exact `WeatherSuggestionResponse` shape for `ADMIN`, `PILOT`, and `VIEWER`, uses `klima-v2-10min` station and observation data with the seven lowercase parameters, ignores quality flags, applies the stated bounds and rounding, returns `available: false` with null fields for provider or data failure, and documents exactly `200`, `400`, `401`, and `404`. `weather-klima-client` and `weather-suggestion-api` verify this.
2. `FlightRequest`, `FlightResponse`, `FlightRecord`, and the backup flight record expose `airPressureHpa`, `humidityPercent`, and `sunDurationSeconds` with the stated bounds, exact decimal or integer rules, null/clear semantics, and migrated nullable columns; invalid values return `400` atomically and preserve unrelated data. `weather-fields-api`, `weather-fields-backup`, and `weather-fields-migration` verify this.
3. Generated OpenAPI and tracked frontend types match the new operation, response, request, and response schema shapes, limits, formats, and descriptions, and repeat generation is unchanged. `weather-fields-openapi` and the updated `frontend/src/api/schema.test.ts` verify this.
4. The creation form, edit dialog, and detail view show and edit the new fields with the stated labels, units, bounds, and null/zero display, the suggestion fills all seven fields without changing `weather`, and the user can overwrite before saving. `weather-fields-frontend` and `weather-fields-browser` verify this.
5. The specifications, architecture document, guide files, and developer guideline are consistent, no active TAWES reference remains, and the Markdown checks pass. `weather-fields-documentation-review` and the Markdown checks verify this.
6. No other flight behavior, authorization rule, transfer format, backup version, dependency, credential, deployment file, or external-service statement changes.

## Optional: Specification changes

`docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `docs/architecture.md`, `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `backend/DEV-GUIDELINES.md` may change only for the klima-v2-10min dataset switch, the three new flight weather fields, the suggestion response and operation description, the backup and migration contract, and the edited guide and architecture statements described in Scope and contract. Keep all other statements consistent and do not change unrelated product behavior, authorization rules, transfer formats, or flight validation rules.
