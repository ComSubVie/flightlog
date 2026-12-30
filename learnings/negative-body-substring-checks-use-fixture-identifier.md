# Negative Body-Substring Checks Use the Fixture Identifier

A non-exposure assertion on a serialized response body must use the fixture identifier the test actually sets, or compare the exact JSON property-name set; a substring for an identifier the fixture never uses passes vacuously.

## What Happened

In FlightLog Feature-T52 run `Feature-T52-20261229-2131`, Evaluator pass 1 found that [WeatherSuggestionApiTest.java](../backend/src/test/java/com/flightlog/backend/WeatherSuggestionApiTest.java:159) asserts the response body does not contain `station-1`, while the local stub in that test uses the station ID `normal-station`. The assertion is therefore vacuous; the non-exposure claim is instead proved by the same test's exact response property-set equality and exact value assertions. This is a test-source observation from `harness/runs/Feature-T52-20261229-2131/evaluation-1.md`, not a claimed run failure, and the finding is advisory.

## Takeaway

For a response non-exposure check, assert against the actual fixture identifier the stub sets, or assert the exact JSON property-name set. A negative substring for a value the fixture never uses cannot detect a leak.

## History

- 2026-12-29 (FlightLog/Feature-T52, run `Feature-T52-20261229-2131`, Evaluator pass 1 candidate verified by Orchestrator against the test source): initial.
