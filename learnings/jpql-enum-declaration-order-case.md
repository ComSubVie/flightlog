# JPQL Enum Declaration Order Needs an Explicit CASE Expression

Ordering a JPQL query by an enum declaration order requires an explicit `case` expression; ordering by the enum field alone sorts by its persisted name.

## What Happened

In FlightLog Feature-T59 run `Feature-T59-20261231-1459`, Evaluator pass 1 discovery 2 observed that [SavedViewRepository.java](../backend/src/main/java/com/flightlog/backend/savedview/SavedViewRepository.java:11) orders saved views by an explicit `case view.kind` expression mapping `PILOTS` through `STATISTICS` to `0` through `5`, then `lower(view.name)`, then `view.id`, and the count query shares the same user and kind predicate. The exact kind, case-insensitive name, and ID order is asserted by `SavedViewApiTest.listsOnlyOwnedViewsWithExactKindOrderFiltersAndPaginationMetadata`, and the backend suite passed in `harness/runs/Feature-T59-20261231-1459/check-5/05-backend-test.log` (exit 0). Evaluator pass 1 recorded the discovery in `harness/runs/Feature-T59-20261231-1459/evaluation-1.md`.

## Takeaway

When a list must follow an enum's declaration order, write an explicit `case` expression in the JPQL `order by` clause that maps each enum constant to its declaration index, and keep the count query predicate identical to the list query. Assert the order with a fixture that covers every constant. Do not rely on ordering by the enum field itself, because it sorts by the persisted string name.

## History

- 2026-12-31 (FlightLog/Feature-T59, run `Feature-T59-20261231-1459`, Evaluator pass 1 discovery, Orchestrator persistence): initial.
