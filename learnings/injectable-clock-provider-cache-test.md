# Injectable Clock for Provider Cache Tests

Give a provider cache with a fixed time-to-live an injectable time source so tests can cross the cache boundary without sleeping or shortening production settings.

## What Happened

In FlightLog Feature-T52 run `Feature-T52-20261229-2131`, [GeosphereWeatherClient.java](../backend/src/main/java/com/flightlog/backend/weather/GeosphereWeatherClient.java) keeps the normal Spring constructor and also exposes a test constructor that injects a `Clock`. `GeosphereWeatherClientTest.cachesSuccessfulStationListForOneHour` advances that clock across the one-hour boundary without sleeping, and `GeosphereWeatherClientTest.doesNotCacheFailedStationLoadAndDoesNotRetry` proves a failed load is not cached. Evaluator pass 1 verified this practice in `harness/runs/Feature-T52-20261229-2131/evaluation-1.md`, with `harness/runs/Feature-T52-20261229-2131/check-3/05-backend-test.log` exiting 0.

## Takeaway

For a long-lived provider cache with a fixed time-to-live, inject a time source instead of shortening the production value or sleeping in tests. Test both sides of the cache boundary and the failed-load path. This is a test design practice and does not change the cache policy defined by the owning specification.

## History

- 2026-12-29 (FlightLog/Feature-T52, run `Feature-T52-20261229-2131`, Implementor candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
