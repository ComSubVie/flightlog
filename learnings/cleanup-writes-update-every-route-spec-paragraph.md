# Cleanup Writes Must Update Every Per-Route Specification Paragraph

When a ticket adds cleanup to an existing write path and documents it in a new specification section, every existing per-route paragraph that describes what that route removes must be updated too.

## What Happened

In FlightLog Feature-T55 run `Feature-T55-20261230-0738`, implementation commit `ae7d14fba7863db2be2e08842157ffc7ee3fd0a7` added attachment cleanup to single-flight deletion in [FlightService.java](../backend/src/main/java/com/flightlog/backend/flight/FlightService.java) and documented it in a new Attachments section at `backend/SPEC.md:199` and in `docs/SPEC.md:57`. Evaluator pass 1 found that the existing `DELETE /api/flights/{id}` paragraph at [backend/SPEC.md](../backend/SPEC.md:121) still said the route "removes only the flight row and its battery link rows", so the same file contradicted itself. The Implementor corrected that paragraph in commit `2055603193962146082bfb9301a4201e63cb473c`, and Evaluator pass 2 verified acceptance in `harness/runs/Feature-T55-20261230-0738/evaluation-2.md`.

## Takeaway

When a ticket changes what an existing endpoint deletes or preserves and the specification adds a new domain section, search the same specification for every existing route paragraph that describes the old behavior and update each one. A new section plus the primary product specification does not remove contradictory per-route statements. The related topic [split-contract-procedure-staleness.md](split-contract-procedure-staleness.md) covers split harness role contracts, not product specification route paragraphs.

## History

- 2026-12-30 (FlightLog/Feature-T55, run `Feature-T55-20261230-0738`, Evaluator pass 1 candidate verified by Evaluator pass 2 and persisted by Orchestrator): initial.
