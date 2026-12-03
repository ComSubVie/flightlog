# Exact Declarations for Built-In Scope Paths

When a built-in path also needs explicit ticket declaration, validate the declaration with its exact path predicate rather than broadening changed-path permissions.

## What Happened

In FlightLog Dev-T11 run `Dev-T11-20261123-1609`, Implementor pass 1 identified that a flat Orchestrator learning topic was accepted as a built-in changed path but rejected as an exact declaration. Evaluator pass 1 verified the narrow correction in `harness/gates/commit-scope.java`: allowance validation accepts the existing `LEARNING_PATH` match while changed-path recognition remains unchanged (`c6200fc71fb178ec2c5e2786ef710055fab71207`, lines 132–135 and 158–165). The exact-declaration and path-shape fixtures exercise the permitted path and denied neighbors (lines 781–845).

## Takeaway

Keep inherent changed-path permission separate from ticket-declaration validation. If a built-in path must also be declared, reuse only its exact path predicate for declaration validation; do not grant the declaration's broader built-in prefix or let it authorize unrelated changed paths.

## History

- 2026-11-23 (FlightLog/Dev-T11, run `Dev-T11-20261123-1609`, Implementor discovery and Evaluator verification): initial.
