# Feature-T62. Fill missing flight weather values from GeoSphere Austria

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/SPEC.md",
    "backend/src/main/java/com/flightlog/backend/flight/FlightRepository.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightWeatherBackfillController.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightWeatherBackfillPreviewResponse.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightWeatherBackfillResponse.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightWeatherBackfillService.java",
    "backend/src/main/java/com/flightlog/backend/weather/GeosphereWeatherClient.java",
    "backend/src/main/java/com/flightlog/backend/weather/WeatherLookupResult.java",
    "backend/src/main/resources/application.yml",
    "backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightWeatherBackfillApiTest.java",
    "backend/src/test/java/com/flightlog/backend/GeosphereWeatherClientTest.java",
    "backend/src/test/java/com/flightlog/backend/WeatherSuggestionApiTest.java",
    "docs/SPEC.md",
    "docs/architecture.md",
    "docs/user-guide-content/admin.md",
    "frontend/SPEC.md",
    "frontend/src/api/schema.d.ts",
    "frontend/src/api/schema.test.ts",
    "frontend/src/api/types.ts",
    "frontend/src/features/flights/weatherBackfill.test.ts",
    "frontend/src/features/flights/weatherBackfill.ts",
    "frontend/src/features/resources/ResourceListView.test.ts",
    "frontend/src/features/resources/ResourceListView.vue",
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

Feature-T52 and Feature-T61 can suggest weather values in the flight form and **Edit flight** dialog, but existing flights keep their saved null values. An administrator needs one explicit, confirmed action that fills only missing weather and wind measurement values on existing flights with GeoSphere Austria suggestions. The action must respect the provider rate limit, never overwrite an existing value, and report partial results when the provider stops the run.

### Source

Source: owner direction in this session: "Can you create a new ticket to apply these suggestions to legacy flights?"; the owner chose an explicit ADMIN-only bulk backfill with one synchronous action, confirmed the recommendation to target every flight with at least one null weather measurement, to fill only null fields without overwriting, and to leave `weather` and other fields unchanged; the owner also said "For the backfill ticket note, that the API has rate limits."; baseline revision `33e61bdf28063b6313f76564f4fec9d0a1725d1e` captured immediately before authoring this ticket.

## Scope and contract

- Prerequisite: Feature-T61. Owner implementation order (2026-12-30): this ticket follows Feature-T61 and precedes Feature-T63, Feature-T59, and Feature-T60. This ticket reads the seven measurement fields added by Feature-T61: `temperatureCelsius`, `windSpeedKmh`, `windGustKmh`, `windDirectionDegrees`, `airPressureHpa`, `humidityPercent`, and `sunDurationSeconds`. Do not rename, add, or remove those fields. Do not fill the free-text `weather` field or any other flight field.
- Add two ADMIN-only endpoints. `GET /api/flights/weather-backfill/preview` returns `200` with `FlightWeatherBackfillPreviewResponse` containing the single required non-null `eligibleFlightCount` (`integer`, `format: int64`, minimum `0`). `POST /api/flights/weather-backfill` takes no request body and returns `200` with `FlightWeatherBackfillResponse` containing these required non-null properties: `candidateCount`, `attemptedCount`, `updatedCount`, and `skippedCount` (all `integer`, `format: int64`, minimum `0`) and `rateLimited` (`boolean`). Both endpoints return `401` without authentication and `403` for `PILOT`, `VIEWER`, or any non-ADMIN caller. The shared annotations also document the standard `400` invalid-input response even though the endpoints accept no parameters or body; do not document `404`, `409`, or any `5xx`. Neither endpoint reads a request body; preview writes no row, audit entry, or token.
- Exact schema descriptions: `eligibleFlightCount` is `Number of flights with at least one missing weather or wind measurement field at the time of the request.`; `candidateCount` is `Number of eligible flights selected when the run started.`; `attemptedCount` is `Number of flights for which a weather suggestion request was started.`; `updatedCount` is `Number of flights where at least one missing weather or wind measurement field was filled.`; `skippedCount` is `Number of attempted flights left unchanged because no usable suggestion value was available.`; and `rateLimited` is `True when the provider rate limit stopped the run before all candidates were attempted.`
- Use exact operation metadata: `GET /api/flights/weather-backfill/preview` has tag `Flights`, operationId `previewFlightWeatherBackfill`, summary `Preview missing flight weather values`, and description `Returns the number of flights with at least one missing weather or wind measurement field. ADMIN only; reads no request body and writes no row, audit entry, or token.`; `POST /api/flights/weather-backfill` has tag `Flights`, operationId `applyFlightWeatherBackfill`, summary `Fill missing flight weather values`, and description `Fills only null weather and wind measurement fields on eligible flights from GeoSphere Austria suggestions. ADMIN only; existing non-null values, the free-text weather field, and all other flight fields stay unchanged. Stops without further provider calls when a provider rate limit response is received and reports partial counts.`
- A flight is eligible when at least one of the seven measurement fields is null. Preview and apply consider every flight regardless of pilot or airfield visibility; ADMIN may read and correct every flight. Count all such flights; do not filter by flight date, import source, or creation time. `eligibleFlightCount` comes from a read-only count with no provider request. Preview sends no provider request and leaves all rows and audits unchanged.
- Apply processes eligible flights in ascending flight ID order. For each candidate, use its airfield latitude and longitude and its `takeoffAt` to request one suggestion through the existing `GeosphereWeatherClient` klima-v2-10min lookup. Fill only fields that are null and have a non-null suggested value. Never overwrite a non-null value. Leave `weather`, `purpose`, `energyUsedWh`, `fuelUsedMl`, `motorRunTimeSeconds`, every resource relationship, and every other flight field unchanged. Construct and validate the resulting context with the existing `FlightContext.normalize` rules, preserving the exact decimal scale of suggested values. If no missing field receives a value, leave the flight unchanged and count it as skipped. If at least one field is filled, update the flight, record one `FLIGHT_CORRECTED` audit entry with summary `Weather suggestion applied`, and count it as updated. A later run must fill only fields that are still null.
- Apply rechecks the current stored values before each update and fills only fields that are still null, so a value saved by another request during the run is never overwritten. When a flight has no remaining missing field at update time, leave it unchanged and count it as skipped. Keep every existing flight validation, overlap, authorization, and audit rule unchanged.
- Counts are exact: `candidateCount` is the eligible count when the run starts; `attemptedCount` is the number of candidate flights for which a provider suggestion request was started; `updatedCount` is the number of flights with at least one newly filled field; `skippedCount` is the number of attempted flights left unchanged; and `attemptedCount` equals `updatedCount` plus `skippedCount`. When the run completes without a rate limit, `attemptedCount` equals `candidateCount`. Unavailable, timed-out, malformed, and non-429 provider errors for one flight make that flight skipped and do not stop the run.
- Rate limits: the GeoSphere Data Hub is rate-limited. Response headers observed at authoring time advertise 5 requests per second and 240 requests per hour. Make provider requests sequentially, one at a time, never in parallel, and reuse the existing one-hour station cache. Add `flightlog.weather.geosphere.backfill-request-interval-millis` with default `200` beside the existing weather settings in `backend/src/main/resources/application.yml`, and ensure consecutive backfill provider request starts are at least that interval apart, including the station-list request. Tests override this setting to `0` except for a focused spacing test. Do not add an automatic retry loop.
- Distinguish provider HTTP `429` from other failures for the backfill. Extend `GeosphereWeatherClient` with a lookup result that reports whether a response was rate-limited while keeping the existing `GET /api/weather/suggestion` contract unchanged: any provider HTTP error, including `429`, still returns `200` with `available: false` and every other property null there. When the backfill receives a `429`, stop immediately, start no further provider request, leave all remaining candidate flights and values unchanged, count the rate-limited flight as attempted and skipped, and return `200` with `rateLimited: true` and the partial counts. Provider failures other than `429` do not set `rateLimited`.
- Frontend API: add `flightlogApi.weather.backfillPreview()` that calls `GET /api/flights/weather-backfill/preview` and returns `FlightWeatherBackfillPreviewResponse`, and `flightlogApi.weather.backfill()` that calls `POST /api/flights/weather-backfill` with no body and returns `FlightWeatherBackfillResponse`. Add both response types to `frontend/src/api/types.ts`. Regenerate and review the tracked `frontend/src/api/schema.d.ts` and the ignored `contracts/openapi.yaml`; do not hand-edit either file.
- Add one ADMIN-only button with the accessible name `Fill missing flight weather` to the Flights register page heading beside `Add Flight`. It is not rendered for `PILOT` or `VIEWER`. Activating it sends one `GET /api/flights/weather-backfill/preview` request. While that request is pending, disable the button and set `aria-busy="true"`. A failed preview leaves the register unchanged and shows the server message in a `role="alert"` element. A preview count of `0` shows the status message `No flights are missing weather values.` and sends no apply request.
- When the preview count is greater than `0`, open a modal `role="alertdialog"` with title `Fill missing flight weather?` and description `Fill missing weather values for <count> flights? The backend requests a weather suggestion for each flight, fills only null fields, and keeps existing values unchanged. The Geosphere service is rate-limited, so the run can stop early and leave some flights unchanged.` Move focus to `Cancel` on open, trap Tab focus inside the dialog, and close it on Escape, backdrop click, or `Cancel` only while no apply request is pending. `Cancel` sends no apply request and returns focus to the `Fill missing flight weather` button. The action button is `Fill weather values`.
- While the apply request is pending, disable both dialog buttons and set `aria-busy="true"` on the dialog. On success, close the dialog, return focus to the `Fill missing flight weather` button, leave the current register rows, filters, page, and sort unchanged, send no additional request, and show this status message in a `role="status"` element: `Updated <updatedCount> of <candidateCount> flights; <skippedCount> flights had no suggestion.` When `rateLimited` is true, append a space and `The weather service rate limit stopped the run; retry later for the remaining flights.` On failure, keep the dialog open, show the server message in a `role="alert"` element, and re-enable both buttons. Ignore a preview or apply response after leaving the Flights register or unmounting.
- Put the preview/apply state, messages, and stale-response guard in `frontend/src/features/flights/weatherBackfill.ts` and cover it in `frontend/src/features/flights/weatherBackfill.test.ts`. Keep the register's existing create, copy, filter, sort, pagination, deletion, and role behavior unchanged.
- Update `backend/SPEC.md` with both endpoints, the exact schemas and metadata, eligibility, null-only fill rule, recheck rule, counts, audit entry, rate limits, interval setting, and `429` stop behavior. Update `docs/SPEC.md` with the backfill action, preview, confirmation, result message, null-only rule, and rate-limit stop. Update `frontend/SPEC.md` with the ADMIN-only button, preview count, dialog, focus, pending, success, failure, and no-extra-request behavior. Update `docs/architecture.md` to mention the ADMIN backfill action and its rate-limited backend provider requests without removing existing external-service statements. Add a short ADMIN task to `docs/user-guide-content/admin.md` for filling missing flight weather values and keep all guide capture definitions unchanged.
- No migration, backup schema change, new flight field, new dependency, credential, deployment file, provider key, flight history transfer change, or automatic background job is part of this ticket. The action does not fill `weather`, `purpose`, energy, fuel, motor run time, or attachments. Do not add a scheduler or startup backfill.
- Prerequisite: Feature-T61.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T62.md`
- `harness/tickets/done/Feature-T62.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/SPEC.md`
- `docs/SPEC.md`
- `docs/architecture.md`
- `docs/user-guide-content/admin.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`

The backend and frontend source and test paths are covered by the built-in `backend/src/` and `frontend/src/` allowances. The listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `weather-backfill-api` in `backend/src/test/java/com/flightlog/backend/FlightWeatherBackfillApiTest.java`: use MockMvc with a local GeoSphere HTTP stub and the backfill interval set to `0`. Assert preview counts every flight with at least one null measurement field, ignores flights with all seven fields set, accepts a partially filled flight, and sends no provider request or write. Assert apply fills only null fields, preserves every existing non-null value, leaves `weather` and every other field unchanged, preserves exact decimal scale, records one `FLIGHT_CORRECTED` audit entry with summary `Weather suggestion applied` per updated flight, records no audit for skipped flights, and reports exact counts with `attemptedCount == updatedCount + skippedCount`. Assert a second run fills nothing new and reports zero updated flights. Assert a flight with an unavailable, timed-out, malformed, or non-429 failing suggestion is skipped while the run continues. Assert the provider receives one station-list request for the run and one observation request per attempted flight in ascending flight ID order, and no request uses a TAWES URL. Assert `ADMIN` is allowed; `PILOT`, `VIEWER`, and other non-ADMIN callers get `403` with no writes; unauthenticated callers get `401`; both operations document exactly `200`, `400`, `401`, and `403` with no `404`, `409`, or `5xx`; and no request body is documented. Assert the rate-limit case: the stub returns `429` for one flight; the run stops immediately, issues no later provider request, leaves remaining flights unchanged, returns `200` with `rateLimited: true`, and reports the partial counts with the rate-limited flight counted as attempted and skipped.
- `weather-backfill-client` in `backend/src/test/java/com/flightlog/backend/GeosphereWeatherClientTest.java` and `backend/src/test/java/com/flightlog/backend/WeatherSuggestionApiTest.java`: assert `GeosphereWeatherClient` distinguishes an HTTP `429` response for the backfill lookup, does not retry it, and still maps a `429` to `200` with `available: false` and every other property null on `GET /api/weather/suggestion`. Assert consecutive backfill provider request starts respect the configured interval using an injected time source or recording sleeper, without a long test sleep, and that the station-list request is included.
- `weather-backfill-openapi` in `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java`: add both operations to the protected-operation and concrete-forbidden inventories, and assert the exact operation tags, operation IDs, summaries, descriptions, status sets, response schemas, property names, types, formats, minimums, required sets, and descriptions. Assert both operations document no request body.
- `weather-backfill-frontend` in `frontend/src/features/flights/weatherBackfill.test.ts`, `frontend/src/features/resources/ResourceListView.test.ts`, `frontend/src/services/flightlogApi.test.ts`, and `frontend/src/api/schema.test.ts`: assert the helper and register send one preview request on activation, render the ADMIN-only button and hide it for `PILOT` and `VIEWER`, disable the trigger while the preview is pending, open the dialog only for a positive count, send no apply request for zero count or cancel, send exactly one apply request after confirmation, ignore stale responses after leaving the register, and show the exact success, rate-limited, zero-count, preview-failure, and apply-failure messages. Assert focus moves to `Cancel`, traps inside the dialog, returns to the trigger on cancel and success, and stays in the dialog on apply failure. Assert the apply pending state disables both dialog buttons, success sends no extra register request, and the register rows, filters, page, and sort stay unchanged. Assert the exact API paths, methods, no request body, generated types, required/nullable sets, and descriptions; a repeat `npm run api:types` must leave the tracked declaration unchanged.
- `weather-backfill-browser` in `frontend/tools/browser-check.mjs`: add the `flight-weather-backfill-admin` scenario that uses CDP request interception for the preview and apply endpoints. Assert the ADMIN button appears, preview count `0` shows its message with no apply request, cancel sends no apply request, confirm sends exactly one apply request, the success message includes the counts, the rate-limited message includes its suffix, and a failed apply keeps the dialog open with the alert. Assert no request reaches the GeoSphere host directly and the PILOT or VIEWER register scenario does not show the backfill button. Keep every existing scenario passing, and add or retain a small development-only opt-in to run only this ticket's named scenario after required setup; the required profile check remains the unmodified full `npm run browser-check` command and a narrowed run is only a development diagnostic.
- `weather-backfill-documentation-review`: update the specification files, architecture document, and administrator guide described in Scope and contract. Search `docs/`, `backend/SPEC.md`, and `frontend/SPEC.md` for stale weather-suggestion statements that say no bulk action exists or that every suggestion writes no row, and make the affected statements true. Record the exact search commands and results in the handoff. Record any stale statement outside the named files as follow-up work instead of editing it.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Backend API annotation changes and generated contract: from `backend/`, run `./gradlew generateOpenApi` and review the ignored `contracts/openapi.yaml`; do not commit it. Run this before the frontend tests because `frontend/src/api/schema.test.ts` reads that generated contract. From `frontend/`, run `npm run api:types`, review the tracked `frontend/src/api/schema.d.ts` diff, and confirm a repeat run leaves it unchanged.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- Profile checks: the execution profile lists `./gradlew generateOpenApi`, `npm run api:types`, and `npm run browser-check`; the runner adds the automatic backend test/Checkstyle and frontend typecheck/test/build checks. Confirm every changed path stays inside the execution profile paths.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`. The Evaluator reruns read-only Prettier check mode with `frontend/node_modules/.bin/prettier --check <exact Markdown paths>` from the repository root; the tool-managed runner's `format-markdown` log provides the write-mode evidence.

## One-time manual verification

None. The provider client is tested against a local stub that reproduces the documented klima-v2-10min endpoints and response shapes; no live provider request is required.

## Acceptance criteria

1. `GET /api/flights/weather-backfill/preview` and `POST /api/flights/weather-backfill` are ADMIN-only, document the exact schemas and metadata, count every eligible flight, and process candidates in ascending flight ID order with exact counts and no request body. `weather-backfill-api` and `weather-backfill-openapi` verify this.
2. Apply fills only null measurement values, never overwrites existing values or `weather`, preserves exact decimals and all other flight fields, rechecks current values, records one `FLIGHT_CORRECTED` audit entry per updated flight, and skips unavailable flights without stopping. `weather-backfill-api` verifies this.
3. Provider requests run sequentially at the configured interval, reuse the station cache, stop immediately on HTTP `429`, report partial counts with `rateLimited: true`, and leave the existing suggestion endpoint unchanged. `weather-backfill-client` and `weather-backfill-api` verify this.
4. The ADMIN-only Flights register button, preview count, confirmation dialog, pending states, focus behavior, exact messages, request counts, rate-limited result, and failure state work, and the button is absent for non-ADMIN roles. `weather-backfill-frontend` and `weather-backfill-browser` verify this.
5. Generated OpenAPI and tracked frontend types match the new operations and schemas, and repeat generation is unchanged. `weather-backfill-openapi` and the updated `frontend/src/api/schema.test.ts` verify this.
6. The specifications, architecture document, and administrator guide are consistent, the Markdown checks pass, and no unrelated behavior, schema, dependency, credential, deployment file, or background job is added.

## Optional: Specification changes

`docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `docs/architecture.md`, and `docs/user-guide-content/admin.md` may change only for the ADMIN backfill endpoints, confirmation, null-only fill rule, exact result and rate-limit behavior, audit entry, and administrator guide task described in Scope and contract. Keep all other statements consistent and do not change unrelated product behavior, authorization rules, fields, or transfer formats.
