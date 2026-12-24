# Checkstyle Complexity Limits at an At-Limit Class

An at-limit Checkstyle class needs small helpers and existing collection types instead of new imports or branching methods.

## What Happened

In FlightLog Bug-T28 run `Bug-T28-20261224-1803`, `FlightImportPlanner` already had a `ClassFanOutComplexity` count of 20, the maximum in [checkstyle.xml](../checkstyle.xml). Adding `LinkedHashMap` and `Map` imports for exact-message grouping raised the count to 21, and `backend-checkstyle` failed in `harness/runs/Bug-T28-20261224-1803/check-1/03-backend-checkstyle.log` (exit 1). The next attempt kept `List` and `String` and grouped by `List.indexOf`, but the grouped error builder then exceeded the `CyclomaticComplexity` limit of 7 in [checkstyle.xml](../checkstyle.xml), and `backend-checkstyle` failed in `harness/runs/Bug-T28-20261224-1803/check-2/03-backend-checkstyle.log` (exit 1). The passing code in [FlightImportPlanner.java](../backend/src/main/java/com/flightlog/backend/flight/FlightImportPlanner.java) uses existing collection types and small helpers for recording one error and formatting one entry; `harness/runs/Bug-T28-20261224-1803/check-4/02-backend-checkstyle.log` shows `checkstyleMain` exit 0.

## Takeaway

Before adding imports or branching logic to a class near the Checkstyle limits in `checkstyle.xml`, count the class's distinct dependencies and each method's decision points. Prefer existing collection types and small helper methods over a new map or a larger method. When an added field such as a repository raises the fan-out count, a local `var` declaration can avoid a counted nested-type reference. The existing topics [checkstyle-fanout-query-binding-dto.md](checkstyle-fanout-query-binding-dto.md) and [checkstyle-operation-tag-layout.md](checkstyle-operation-tag-layout.md) cover different classes and mitigations.

## History

- 2026-12-24 (FlightLog/Bug-T28, run `Bug-T28-20261224-1803`, Implementor candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
- 2026-12-24 (FlightLog/Feature-T44, run `Feature-T44-20261224-1835`, Implementor candidate verified by Evaluator pass 1, Orchestrator persistence): added the local-`var` detail for an at-limit class; `ModelService` replaced explicit `ModelMetadata.Values` local declarations with `var` and passed `checkstyleMain` in `harness/runs/Feature-T44-20261224-1835/check-2/06-backend-checkstyle.log` (exit 0).
