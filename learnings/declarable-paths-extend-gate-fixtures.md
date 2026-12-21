# Declarable Paths Extend Generated Gate Fixtures

Adding exact entries to `CommitScope.DECLARABLE_PATHS` automatically adds one declared and one undeclared self-test fixture pair per entry.

## What Happened

In FlightLog Optimization-T1 (run `Optimization-T1-20261221-1354`), `23a3307c69af2e186778f5e5d1557203608ecd91` added eight exact entries to `DECLARABLE_PATHS` in [commit-scope.java](../harness/gates/commit-scope.java) without changing [CommitScopeTest.java](../harness/gates/CommitScopeTest.java). `CommitScopeTest` builds its exact-declaration fixtures from `DECLARABLE_PATHS`, so `java harness/gates/commit-scope.java --self-test` grew from the 838 fixtures recorded in [token-usage-backlog.md](../harness/token-usage-backlog.md) to `OK: 846 commit-scope fixtures` in `harness/runs/Optimization-T1-20261221-1354/check-2/02-profile-2.log` exit 0. The Evaluator pass 1 verified this in `harness/runs/Optimization-T1-20261221-1354/evaluation-1.md`.

## Takeaway

When a ticket adds exact declarable paths to `DECLARABLE_PATHS`, the existing generated self-test fixtures cover the new declared and undeclared controls without editing `CommitScopeTest.java`. Check that the self-test fixture count grows by at least one pair per entry, and keep separate bounded probes for neighbor rejection, allowance-only rejection, and built-in path acceptance.

## History

- 2026-12-21 (FlightLog/Optimization-T1, run `Optimization-T1-20261221-1354`, Implementor candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
