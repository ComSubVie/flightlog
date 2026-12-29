# Browser-Check Direct External Host Listener

A browser check that must prove the browser makes no direct request to an external provider host needs a scenario-local CDP network listener, because the shared API event recorder only watches `/api` requests.

## What Happened

In FlightLog Feature-T52 run `Feature-T52-20261229-2131`, the new `flight-weather-suggestion-admin` scenario in [browser-check.mjs](../frontend/tools/browser-check.mjs) intercepts `GET /api/weather/suggestion`. The shared API-event recorder ignores requests outside `/api`, so the scenario attaches a temporary CDP `Network.requestWillBeSent` listener for the GeoSphere host, asserts the recorded host list is empty, and removes the listener in `finally`. The scenario passed in `harness/runs/Feature-T52-20261229-2131/check-3/03-profile-3.log` (exit 0, scenario PASS) and Evaluator pass 1 verified the practice in `harness/runs/Feature-T52-20261229-2131/evaluation-1.md`.

## Takeaway

When a browser scenario must prove that the browser never contacts an external provider host directly, add a scenario-local CDP network listener for that host and remove it in `finally`. Do not rely only on the shared `/api` request event list. This supplements the existing browser-check lifecycle rules.

## History

- 2026-12-29 (FlightLog/Feature-T52, run `Feature-T52-20261229-2131`, Implementor candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
