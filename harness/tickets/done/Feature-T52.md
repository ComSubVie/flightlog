# Feature-T52. Suggest flight weather and wind from GeoSphere Austria

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/SPEC.md",
    "backend/src/main/java/com/flightlog/backend/weather/GeosphereWeatherClient.java",
    "backend/src/main/java/com/flightlog/backend/weather/WeatherController.java",
    "backend/src/main/java/com/flightlog/backend/weather/WeatherService.java",
    "backend/src/main/java/com/flightlog/backend/weather/WeatherSuggestionResponse.java",
    "backend/src/main/resources/application.yml",
    "backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java",
    "backend/src/test/java/com/flightlog/backend/GeosphereWeatherClientTest.java",
    "backend/src/test/java/com/flightlog/backend/WeatherSuggestionApiTest.java",
    "docs/SPEC.md",
    "docs/architecture.md",
    "docs/user-guide-content/admin.md",
    "docs/user-guide-content/pilot.md",
    "frontend/SPEC.md",
    "frontend/src/api/schema.d.ts",
    "frontend/src/api/schema.test.ts",
    "frontend/src/api/types.ts",
    "frontend/src/features/flights/weatherSuggestion.test.ts",
    "frontend/src/features/flights/weatherSuggestion.ts",
    "frontend/src/features/resources/ResourceDetailView.vue",
    "frontend/src/features/resources/ResourceEditor.vue",
    "frontend/src/features/resources/flightCorrection.test.ts",
    "frontend/src/features/resources/ResourceListView.test.ts",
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

The optional weather and wind fields on a flight must be entered by hand today. This ticket adds an explicit lookup action in the flight creation form and the **Edit flight** dialog. The backend finds the nearest Austrian TAWES weather station for the selected airfield coordinates and the closest 10-minute observation to the takeoff time, then returns a suggestion. The user always decides whether to use the suggestion and can overwrite every suggested value before saving.

### Source

Source: owner request in the reported missing features: "For weather and wind information you can also integrate weather api services (for austria probably the ZAMG API) and correspond it with the airfield coordinates. But let the user overwrite those in case they are not correct."; baseline revision `6d09660e905a7b8ef5aef7c168cf6adb6fb2e1d9` captured immediately before authoring this ticket.

## Scope and contract

- Prerequisite: Feature-T51 must be implemented first. This ticket uses the flight context fields `temperatureCelsius`, `windSpeedKmh`, `windGustKmh`, and `windDirectionDegrees` added by Feature-T51. Do not add or rename those fields here.
- Add one read-only authenticated endpoint `GET /api/weather/suggestion` with required query parameters `airfieldId` (positive `int64`) and `takeoffAt` (`string`, `format: date-time`). It returns `200` with `WeatherSuggestionResponse` for `ADMIN`, `PILOT`, and `VIEWER`; `401` for unauthenticated callers; `400` for a missing, non-numeric, or non-positive `airfieldId`, a missing or invalid `takeoffAt`, or invalid parameter text; and `404` for an unknown airfield or an airfield the caller cannot read. The operation documents exactly `200`, `400`, `401`, and `404`, and no `403`, `409`, or `5xx`. It reads no request body and writes no row, audit entry, or token.
- `WeatherSuggestionResponse` has these required properties: `available` (`boolean`), `stationName` (required nullable `string`), `observedAt` (required nullable `string` with `format: date-time`), `temperatureCelsius` (required nullable `number`), `windSpeedKmh` (required nullable `number`), `windGustKmh` (required nullable `number`), and `windDirectionDegrees` (required nullable `integer`, `format: int32`). Every property is emitted, including explicit nulls. `available` is false when the provider is unavailable, no active station is within 50 km, the station observation has no usable parameters, or the response is malformed; in that case every other property is null. A provider timeout or HTTP error must return this same `200` unavailable response instead of an error. The endpoint adds no station ID, raw response, provider error text, or coordinates to the response.
- `GeosphereWeatherClient` calls the public GeoSphere Austria Data Hub v1 (formerly ZAMG) with Java `HttpClient` and the existing JSON library, using a configurable base URL in `backend/src/main/resources/application.yml`: `flightlog.weather.geosphere.base-url`, default `https://dataset.api.hub.geosphere.at/v1`, overridden in tests by the Spring property. Use a bounded request timeout (5 seconds) and no retry loop. Load active stations from `GET {base}/station/current/tawes-v1-10min/filter?is_active=true`; read `matching_stations[].id`, `.name`, `.lat`, and `.lon`; choose the nearest station by great-circle distance using the airfield latitude and longitude; accept only a station within 50 km. Cache a successful station list in memory for one hour and do not cache a failed load. Read observations from `GET {base}/station/historical/tawes-v1-10min?parameters=TL,FF,DD,FFX&start=<UTC-minute>&end=<UTC-minute>&station_ids=<station-id>`, where `<UTC-minute>` is the takeoff instant truncated down to the nearest 10-minute UTC boundary in `yyyy-MM-dd'T'HH:mm` text with no zone suffix. Choose the returned timestamp that equals that boundary and read `features[0].properties.parameters.TL.data[0]` for temperature, `FF` for wind speed, `DD` for wind direction, and `FFX` for wind gust. When a parameter is null or absent, its suggestion field is null. Convert wind speed and gust from m/s to km/h by multiplying by 3.6 and rounding half up to one decimal place. Round temperature half up to one decimal place. Round wind direction half up to the nearest whole degree and normalize it to 0 through 359. Set `observedAt` to the returned timestamp and `stationName` to the station name. Tests use a local HTTP stub instead of the live service and assert the exact URLs, query parameters, caching, timeout, error, null, unit conversion, nearest-station, and 50 km cases.
- Add `flightlog.weather.geosphere.timeout-millis` with default `5000` beside the base URL. Do not add an API key, credential, dependency, or deployment file. The default endpoint is public.
- Frontend API client: add `flightlogApi.weather.suggestion({ airfieldId, takeoffAt })` that calls `GET /api/weather/suggestion` with the existing query-string helper and returns `WeatherSuggestionResponse`. Add `WeatherSuggestionResponse` to `frontend/src/api/types.ts`. Regenerate and review the tracked `frontend/src/api/schema.d.ts` and the ignored `contracts/openapi.yaml`; do not hand-edit either file.
- Add one visible button with the accessible name `Use weather suggestion` to the flight creation form and the **Edit flight** dialog, near the weather and wind fields. It is visible to `ADMIN` and `PILOT` callers who can create or correct that flight. It does not fetch on form open or when the airfield or takeoff time changes; it sends one request only when the user activates it. If the selected airfield or takeoff time is missing or invalid, it sends no request and shows the inline message `Select an airfield and takeoff time first.`; that request-count requirement must be asserted. While a request is pending, disable the button, keep the rest of the draft usable, and ignore a response that arrives after the airfield, takeoff time, or form target changes or after unmount. A response with `available: true` replaces only the `temperatureCelsius`, `windSpeedKmh`, `windGustKmh`, and `windDirectionDegrees` draft fields; null values clear those draft fields. It leaves `weather` and every other field unchanged, shows `Weather suggestion from <stationName>. You can edit the values before saving.`, and leaves focus on the button. A response with `available: false` leaves the draft unchanged and shows `No weather suggestion available. Enter weather values manually.`. A failed request leaves the draft unchanged and shows the server message in a `role="alert"` element. The user can edit every suggested value before saving. The suggestion is not stored separately; only the saved draft values are persisted.
- Update `docs/SPEC.md`, `backend/SPEC.md`, and `frontend/SPEC.md` with the endpoint, provider mapping, user action, overwrite rule, unavailable state, and roles. Update `docs/architecture.md` because its system context and container statements currently say OpenStreetMap and Google Fonts are the only external services and that the server fetches no external data: add the GeoSphere Austria Data Hub external service, the backend outbound request, and the provider's role. Keep the existing OpenStreetMap, font, website, and MA-DB statements true. In `docs/user-guide-content/admin.md` and `docs/user-guide-content/pilot.md`, add a short sentence that the flight form can request a weather suggestion for the selected airfield and that the user may overwrite the suggested values; keep all other guide text and capture definitions unchanged.
- No database migration, backup schema change, flight context field change, weather condition text lookup, historical archive lookup, provider key handling, or automatic weather save is part of this ticket. Do not change any flight create, correction, validation, or authorization rule beyond the new suggestion endpoint and button.
- Prerequisite: Feature-T51.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T52.md`
- `harness/tickets/done/Feature-T52.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/SPEC.md`
- `docs/SPEC.md`
- `docs/architecture.md`
- `docs/user-guide-content/admin.md`
- `docs/user-guide-content/pilot.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`

The backend and frontend source/test paths are covered by the built-in `backend/src/` and `frontend/src/` allowances. The listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `weather-client` in `backend/src/test/java/com/flightlog/backend/GeosphereWeatherClientTest.java`: start a local HTTP stub and assert the exact station-filter and historical-observation URLs and query parameters, including the truncated 10-minute UTC start/end. Assert nearest-station selection, the inclusive 50 km distance boundary and the next station just beyond it, one-hour station caching, no caching of a failed station load, a 5-second timeout, non-200 and malformed JSON responses returning unavailable, null parameter handling, m/s to km/h conversion and half-up rounding, temperature rounding, wind-direction rounding and 0/359 normalization, and no retry loop. No live network request may occur.
- `weather-suggestion-api` in `backend/src/test/java/com/flightlog/backend/WeatherSuggestionApiTest.java`: assert the endpoint's exact properties, required set, nullable set, types, formats, and descriptions in the generated OpenAPI; assert `ADMIN`, `PILOT`, and `VIEWER` can call it; assert `400` for missing, non-numeric, non-positive, or invalid `airfieldId` and `takeoffAt`, `401` unauthenticated, and `404` for unknown and unreadable airfields; assert `available: false` with null fields for provider failure; assert a successful suggestion does not write rows or audits and returns no station ID or raw provider data. Assert the route-and-authorization inventory in `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java` includes `GET /api/weather/suggestion` and documents no `403`.
- `weather-suggestion-frontend` in `frontend/src/features/flights/weatherSuggestion.test.ts`, `frontend/src/features/resources/ResourceListView.test.ts`, and `frontend/src/features/resources/flightCorrection.test.ts`: assert the helper sends one request only on activation, not on open or input change; assert missing airfield or takeoff sends no request and shows the message; assert pending disables the button and stale responses are ignored after input or target changes and unmount; assert a successful suggestion replaces only the four weather/wind draft fields, clears null fields, leaves `weather` and all other fields unchanged, and leaves focus on the button; assert unavailable and failed responses leave the draft unchanged and show their stated messages; assert saving the overwritten draft sends the edited values in `POST /api/flights` and `PUT /api/flights/{id}`. Update `frontend/src/api/schema.test.ts` and `frontend/src/services/flightlogApi.test.ts` for the new type, operation, and query encoding.
- `weather-suggestion-browser` in `frontend/tools/browser-check.mjs`: add the `flight-weather-suggestion-admin` scenario. Use CDP request interception to fulfill `GET /api/weather/suggestion` with a deterministic suggestion, then activate `Use weather suggestion` in the creation form and assert the four fields fill, `weather` stays unchanged, and the user can overwrite a suggested value before saving exactly one `POST /api/flights` with the overwritten value. Exercise an unavailable response and a failed response and assert the draft stays unchanged. Assert no request starts when the airfield or takeoff time is missing, and assert the browser never calls the GeoSphere host directly. Keep every existing scenario passing.
- `weather-suggestion-documentation-review`: update the three specification files, `docs/architecture.md`, and the two guide files as described in Scope and contract. Search `docs/architecture.md` for statements that the backend makes no external requests and make them true without removing unrelated external-service descriptions. Record the exact search commands and results in the handoff.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Backend API annotation changes and generated contract: from `backend/`, run `./gradlew generateOpenApi` and review the ignored `contracts/openapi.yaml`; do not commit it. Run this before the frontend tests because `frontend/src/api/schema.test.ts` reads that generated contract. From `frontend/`, run `npm run api:types`, review the tracked `frontend/src/api/schema.d.ts` diff, and confirm a repeat run leaves it unchanged.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- Profile checks: the execution profile lists `./gradlew generateOpenApi`, `npm run api:types`, and `npm run browser-check`; the runner adds the automatic backend test/Checkstyle and frontend typecheck/test/build checks. Confirm every changed path stays inside the execution profile paths.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`. The Evaluator reruns read-only Prettier check mode with `frontend/node_modules/.bin/prettier --check <exact Markdown paths>` from the repository root; the tool-managed runner's `format-markdown` log provides the write-mode evidence.

## One-time manual verification

None. The provider client is tested against a local stub that reproduces the documented GeoSphere endpoints and response shapes; no live provider request is required.

## Acceptance criteria

1. `GET /api/weather/suggestion` returns the exact `WeatherSuggestionResponse` shape for `ADMIN`, `PILOT`, and `VIEWER`, resolves the nearest active TAWES station within 50 km by airfield coordinates, reads the 10-minute UTC observation at the takeoff boundary, converts units as stated, returns `available: false` with null fields for provider or data failure, and documents exactly `200`, `400`, `401`, and `404`. `weather-suggestion-api` and `weather-client` verify this.
2. The creation form and edit dialog contain only the explicit `Use weather suggestion` action, fill only the four weather/wind fields on success, leave all other fields unchanged, preserve the draft on unavailable or failed responses, and let the user overwrite before saving. `weather-suggestion-frontend` and `weather-suggestion-browser` verify this.
3. The generated OpenAPI and tracked frontend types match the new operation and response, repeat generation is unchanged, and no existing flight behavior or authorization rule changes.
4. The specifications, architecture document, and guide sentences are updated and consistent, the Markdown checks pass, and no database, backup, dependency, credential, or deployment change is present.

## Optional: Specification changes

`docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `docs/architecture.md`, `docs/user-guide-content/admin.md`, and `docs/user-guide-content/pilot.md` may change only for the weather suggestion endpoint, provider mapping, external-service description, UI action, overwrite rule, and unavailable state described in Scope and contract. Do not change unrelated product behavior, existing external-service statements, authorization rules, or flight validation rules.
