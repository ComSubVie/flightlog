# JPQL Aggregate Row Decoding Shapes

Grouped and bounded JPQL aggregate queries return `Object[]` rows with different column positions, so keep their positional decoding separate.

## What Happened

In FlightLog Feature-T44 run `Feature-T44-20261224-1835`, [FlightRepository.java](../backend/src/main/java/com/flightlog/backend/flight/FlightRepository.java) added grouped queries `summarizeFlightsByPilotIds` and `summarizeFlightsByModelIds` that return `[id, count, durationSum]` rows, and bounded queries `summarizeFlightsByPilotId` and `summarizeFlightsByModelId` that return one `[count, durationSum]` row. [PilotService.java](../backend/src/main/java/com/flightlog/backend/pilot/PilotService.java) and [ModelService.java](../backend/src/main/java/com/flightlog/backend/model/ModelService.java) decode each shape with its own positional indexes. The Implementor reported that sharing one `[0]`/`[1]` decoder produced wrong development sums; that observation was not retained as a run log. The exact sums and isolation between pilots and models are checked by `PilotModelFlightSummaryApiTest.pilotAndModelSummariesCountExactlyEveryFlightForEveryRole`, which passed in `harness/runs/Feature-T44-20261224-1835/check-2/05-backend-test.log` (exit 0) and in the Evaluator's backend rerun in `harness/runs/Feature-T44-20261224-1835/evaluation-1.md`.

## Takeaway

When a repository returns both grouped and bounded aggregate rows as `Object[]`, keep one decoder per row shape or use typed projections. Do not share a `[0]`/`[1]` decoder between a grouped row that starts with the group key and a bounded row that starts with the count.

## History

- 2026-12-24 (FlightLog/Feature-T44, run `Feature-T44-20261224-1835`, Implementor candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
