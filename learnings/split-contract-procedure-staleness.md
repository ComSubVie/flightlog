# Split Contract Procedure Staleness

A later change to a split role contract must update every selected procedure path, because a core precedence clause does not remove contradictory procedure text.

## What Happened

In FlightLog ticket Agent-T66 run `Agent-T66-20261214-2205`, pass 1 updated the Orchestrator core and related role contracts for shared compliance-branch audit batches. Agent-T70 had already split the Orchestrator contract into a core and conditional procedures, and `harness/roles/procedures/orchestrator/audit.md` still instructed the Orchestrator to dispatch an Evaluator and run audit evaluation. The independent Evaluator pass 1 returned `awaiting-human` with Finding 1 because the core precedence clause did not satisfy document agreement. The owner-directed ticket refinement commit `16c2d7d` added the audit procedure path, and pass 2 commit `b0c3d3b` aligned the procedure with the core. Evaluator pass 2 verified the agreement.

## Takeaway

When a ticket changes a role contract that a split created, inspect every selected procedure path for stale rules and include required procedure paths in the ticket's scope allowances. Do not rely on a core precedence clause to fix contradictory procedure instructions; update the procedure text and test document agreement.

## History

- 2026-12-14 (FlightLog/Agent-T66, run `Agent-T66-20261214-2205`, Implementor pass 2 and Evaluator pass 2): initial.
