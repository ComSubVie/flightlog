# Bug-T33. Skip weather-backfill flights when provider values fail validation

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/SPEC.md",
    "backend/src/main/java/com/flightlog/backend/flight/FlightWeatherBackfillService.java",
    "backend/src/test/java/com/flightlog/backend/FlightWeatherBackfillApiTest.java"
  ],
  "checks": []
}
```

## Intent

The ADMIN weather backfill action fills null flight weather measurements from GeoSphere Austria suggestions. A provider observation can contain a numeric value that has valid JSON syntax but violates a `FlightContext` rule, such as a temperature outside -100 through 100 degrees Celsius or a negative wind speed or gust. The current backfill passes the merged context to `FlightContext.normalize`, which throws this validation error and makes `POST /api/flights/weather-backfill` return `400`. The run stops instead of skipping that flight. The backfill must skip the affected flight, keep the run going, and report it in `skippedCount`.

### Source

Source: Run `Feature-T62-20261230-2222`, `evaluation-1.md` `## Findings` OUT OF SCOPE entry (if the active run folder is absent, read the same run-folder basename under `harness/archive/runs/Feature-T62-20261230-2222/`): "a provider observation whose numeric value is syntactically valid but violates an existing `FlightContext` range rule (for example a temperature outside -100 through 100, or a negative wind speed or gust) would make `FlightContext.normalize` throw in `BackfillUpdater.update` and end the run with a `400` instead of skipping that flight." At baseline revision `756c605fa041fca57e121965c7f22edd33077ffb`: `backend/src/main/java/com/flightlog/backend/flight/FlightWeatherBackfillService.java:91` calls `FlightContext.normalize` for the merged values; `backend/src/main/java/com/flightlog/backend/flight/FlightContext.java:179-196` applies the temperature, wind sign, wind direction, air pressure, humidity, sun duration, energy, fuel, and motor-run-time rules; and `backend/src/main/java/com/flightlog/backend/weather/GeosphereWeatherClient.java:293-301` leaves temperature range and wind speed and gust sign unvalidated before it returns a suggestion.

## Scope and contract

- When a provider suggestion would fill a missing flight measurement field with a value that violates any existing `FlightContext` validation rule, skip that flight. The run must not return `400` for this input class. Skip the whole flight even when another suggested value for the same flight is valid; do not write only the valid suggested fields.
- A skipped flight must stay unchanged across every stored field and relationship, record no `FLIGHT_CORRECTED` audit entry, increment `skippedCount`, and keep `attemptedCount` equal to `updatedCount` plus `skippedCount`. The run continues with later candidates and returns `200` with the existing `FlightWeatherBackfillResponse` schema and `rateLimited` unchanged.
- A provider value for a field that is already non-null is ignored as before and never overwrites the stored value. In-range provider values, including allowed boundary values, still fill missing fields and count as updated as before.
- Do not change existing `FlightContext` validation rules, allowed ranges, `400` validation responses for direct flight API requests, or exact decimal scale preservation. Do not change `GeosphereWeatherClient` parsing, provider request sequencing, station caching, or rate-limit handling. Do not change `GET /api/weather/suggestion`, the backfill OpenAPI contract or generated types, or the frontend backfill register behavior and messages.
- In `backend/SPEC.md`, update the bullet beginning ``- `GET /api/flights/weather-backfill/preview` and `POST /api/flights/weather-backfill` are authenticated ADMIN-only endpoints with bearer security.`` so it states that a provider suggestion value that violates an existing `FlightContext` validation rule skips that flight without stopping the run and counts the flight as attempted and skipped. Keep every other weather-backfill, provider-client, and weather-suggestion statement unchanged.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T33.md`
- `harness/tickets/done/Bug-T33.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/SPEC.md`

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- Add a test in `backend/src/test/java/com/flightlog/backend/FlightWeatherBackfillApiTest.java` that uses the local GeoSphere stub with observations that produce an out-of-range temperature and a negative wind speed or gust. Create flights that cover each of these outcomes in one apply run: a flight whose only missing field receives the out-of-range temperature value is skipped; a flight with multiple missing fields where one suggestion is valid and another violates a rule is skipped with no partial fill; a flight whose missing field receives an allowed boundary value is updated; and a later flight with a valid in-range suggestion is updated. Assert `POST /api/flights/weather-backfill` returns `200`, the exact `candidateCount`, `attemptedCount`, `updatedCount`, and `skippedCount`, `rateLimited: false`, the unchanged serialized flight for each skipped flight, zero `Weather suggestion applied` audit entries for each skipped flight, one audit entry for each updated flight, one station-list request, one observation request per attempted flight in candidate order, and no `400` response.
- Keep the existing `applySkipsFailedSuggestionsAndContinues`, rate-limit, and second-run tests unchanged and passing. Keep the existing `FlightContextApiTest` validation cases passing so the range rules stay enforced for direct flight requests.
- Standard project checks: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`; both must pass. No API annotation changes are required, so do not regenerate `contracts/openapi.yaml` or frontend types.
- For the Markdown change to `backend/SPEC.md`, run `git diff --check`. The tool-managed runner runs the repository Markdown formatting command in write mode before the implementation commit and in read-only mode on a committed tree; the applicable formatting log must exit 0.

## One-time manual verification

- None.

## Acceptance criteria

- An apply run whose provider suggestion would fill a missing field with a value that violates any existing `FlightContext` validation rule returns `200`, skips the entire affected flight without partial writes or an audit entry, counts it as attempted and skipped, and continues to later flights.
- A flight with one invalid and one valid suggested missing value is skipped completely. A flight with an allowed boundary value or an ordinary in-range value still updates as before.
- Existing `FlightContext` validation rules and direct flight API `400` responses, `GeosphereWeatherClient` parsing, provider rate-limit behavior, `GET /api/weather/suggestion`, the backfill OpenAPI contract, and the frontend backfill UI stay unchanged.
- `backend/SPEC.md` states the skip behavior in the weather-backfill bullet, and the implementation commit changes only the execution-profile paths.
- From `backend/`, `./gradlew test` and `./gradlew checkstyleMain` pass, and `git diff --check` passes.

## Optional: Specification changes

`backend/SPEC.md` changes as described in Scope and contract. Confirm the weather-backfill bullet and the unchanged suggestion and client descriptions contain no contradictory statement. Do not edit other specifications.
