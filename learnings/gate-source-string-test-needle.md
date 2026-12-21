# Gate Source-String Test Needles

A durable harness test that injects behavior into a gate by exact source replacement needs the replaced line kept verbatim in a shared helper that all gate modes call.

## What Happened

In FlightLog Optimization-T3 run `Optimization-T3-20261221-1508`, the Implementor added a report mode to [commit-scope.java](../harness/gates/commit-scope.java) and factored the scope predicate into `checkPathScope`. An existing scenario in [run-ticket-gate-extensions.node-test.mjs](../harness/scripts/run-ticket-gate-extensions.node-test.mjs) replaces the exact source line `if (!isBuiltIn(path) && !(isDeclarable(path) && declared.contains(path))) {` with a rejecting variant. Keeping that line verbatim inside `checkPathScope` at [commit-scope.java:238](../harness/gates/commit-scope.java) and calling the helper from both gate modes kept the replacement matching both modes; the scenario `closeout formatting and scope failures do not move the ticket` passes in `harness/runs/Optimization-T3-20261221-1508/check-1/01-profile-1.log` exit 0. Evaluator pass 1 independently verified the needle at `evaluation-1.md`.

## Takeaway

When a test injects behavior into real gate source by exact text replacement, keep the replaced line intact in one shared helper and call that helper from every new mode. If the line moves or is duplicated per mode, the replacement either stops matching or changes only one mode. Check the source-string consumers before refactoring a predicate the test suite patches. A development failure that motivated the change should be retained if claimed; otherwise state the visible constraint only.

## History

- 2026-12-21 (FlightLog/Optimization-T3, run `Optimization-T3-20261221-1508`, Implementor pass 1 candidate, verified by Evaluator pass 1): initial addition.
