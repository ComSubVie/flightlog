# Nullable Positive Duration Formatter Zero Collapse

Reusing `formatDuration` for a nullable positive-seconds detail field renders `—` for both null and zero, so the "zero cannot appear" rule must rely on server validation and tests.

## What Happened

In FlightLog Feature-T51 run `Feature-T51-20261229-1930`, the flight detail view displays `Motor run time` with the shared `formatDuration` helper in [ResourceDetailView.vue](../frontend/src/features/resources/ResourceDetailView.vue:1108). [flightStatistics.ts](../frontend/src/features/statistics/flightStatistics.ts:127) returns `—` when the input is `null` or `<= 0`. The backend `FlightContext.requireMotorRunTime` ([FlightContext.java](../backend/src/main/java/com/flightlog/backend/flight/FlightContext.java:260)) rejects values below `1`, and the API tests assert that `0` returns `400`. Evaluator pass 1 verified the formatter, the view binding, the backend validator, and the tests, and the Orchestrator checked the cited source lines.

## Takeaway

When a detail view reuses a duration formatter for a field that the server requires to be positive, document that the view shows `—` for a hypothetical zero, and keep the zero rejection in server validation and API tests. The formatter is presentation, not validation.

## History

- 2026-12-29 (FlightLog/Feature-T51, run `Feature-T51-20261229-1930`, Evaluator pass 1 candidate verified in source, independently checked by Orchestrator): initial.
