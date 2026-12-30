# Injectable Clock for Provider Cache Tests

Give a provider cache with a fixed time-to-live an injectable time source so tests can cross the cache boundary without sleeping or shortening production settings.

## What Happened

In FlightLog Feature-T52 run `Feature-T52-20261229-2131`, [GeosphereWeatherClient.java](../backend/src/main/java/com/flightlog/backend/weather/GeosphereWeatherClient.java) keeps the normal Spring constructor and also exposes a test constructor that injects a `Clock`. `GeosphereWeatherClientTest.cachesSuccessfulStationListForOneHour` advances that clock across the one-hour boundary without sleeping, and `GeosphereWeatherClientTest.doesNotCacheFailedStationLoadAndDoesNotRetry` proves a failed load is not cached. Evaluator pass 1 verified this practice in `harness/runs/Feature-T52-20261229-2131/evaluation-1.md`, with `harness/runs/Feature-T52-20261229-2131/check-3/05-backend-test.log` exiting 0.

In FlightLog Feature-T62 run `Feature-T62-20261230-2222`, [GeosphereWeatherClientTest.java](../backend/src/test/java/com/flightlog/backend/GeosphereWeatherClientTest.java:446) injected a mutable `Clock`, a 200 ms configured backfill interval, and a recording sleeper that advances the clock by the requested interval, then asserted the station-list and observation request-start timestamps are 200 ms apart without a real sleep; the backend suite passed in `harness/runs/Feature-T62-20261230-2222/check-2/05-backend-test.log` (exit 0). Evaluator pass 1 verified the pattern in `harness/runs/Feature-T62-20261230-2222/evaluation-1.md` and noted that a sleeper that always advances a fixed value proves spacing but not the no-unnecessary-sleep path.

## Takeaway

For a long-lived provider cache with a fixed time-to-live, inject a time source instead of shortening the production value or sleeping in tests. Test both sides of the cache boundary and the failed-load path. This is a test design practice and does not change the cache policy defined by the owning specification. For request pacing, inject a clock and a recording sleeper and assert consecutive request-start timestamps are at least the configured interval apart, including the station-list request, without a long real sleep. Advance the clock by the requested wait in the sleeper when the test must also prove a sleep is skipped once the interval has elapsed.

## History

- 2026-12-29 (FlightLog/Feature-T52, run `Feature-T52-20261229-2131`, Implementor candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
- 2026-12-30 (FlightLog/Feature-T62, run `Feature-T62-20261230-2222`, Evaluator pass 1 discovery verified and Orchestrator persistence): added the provider request-spacing test case.
