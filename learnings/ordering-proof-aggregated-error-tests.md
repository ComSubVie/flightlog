# Ordering-Proof Aggregated Error Tests

When an aggregated error message must list items in input order, build the test input so that input order differs from any natural sorted order.

## What Happened

In FlightLog Bug-T27 run `Bug-T27-20261224-1630`, Evaluator pass 1 discovered that the combined flight-import association error message lists mismatches in input row order, model before battery within a row, and `batteryKeys` order. The test `FlightImportApiTest.multipleAssociationMismatchesAreCollectedAcrossRowsWithExactCombinedMessage` in [FlightImportApiTest.java](../backend/src/test/java/com/flightlog/backend/FlightImportApiTest.java) builds a row whose unassociated battery keys are in the reverse of their sorted order and gives every CSV context column a name different from the resolved name. The exact expected message therefore fails for a sorted-order or context-name implementation. The Evaluator verified the test against the committed implementation `e02c1f7f1e0abb830ddf43296f9b99abc8ae08d0` and the fresh backend rerun in `harness/runs/Bug-T27-20261224-1630/evaluation-1.md`.

## Takeaway

To prove an ordering or name-source claim in an exact message assertion, make the required order differ from a natural sorted order in the input, and make the raw input names differ from the resolved names the message must contain. An input that is already sorted or named the same way lets a wrong implementation pass the assertion.

## History

- 2026-12-24 (FlightLog/Bug-T27, run `Bug-T27-20261224-1630`, Evaluator pass 1 discovery, Orchestrator persistence): initial.
