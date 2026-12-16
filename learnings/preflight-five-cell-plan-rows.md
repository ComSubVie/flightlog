# Preflight Requires Four Ticket Row Cells

A plan migrated to five ticket-row cells breaks preflight until `preflight.java` accepts the trailing `Tokens` cell.

## What Happened

In FlightLog Agent-T63 run `Agent-T63-20261216-134639`, the ticket changed `harness/scripts/run-ticket.mjs` to tolerate four-cell and five-cell ticket rows and added `harness/scripts/token-usage.mjs` to add a trailing `Tokens` column. `harness/gates/preflight.java:254-261` still requires `row.cells().size() == 4`, and that file was outside the ticket's execution-profile paths. The runner test `runner-four-and-five-cell-compatibility` at `harness/scripts/run-ticket.node-test.mjs:1206` overrides that predicate only in its fixture copy of preflight (`harness/scripts/run-ticket.node-test.mjs:1225-1230`). The Implementor discovered the limitation and the Evaluator verified it in `harness/runs/Agent-T63-20261216-134639/evaluation-1.md` with check evidence `check-2/06-profile-2.log` and `check-2/08-profile-4.log`.

## Takeaway

A later ticket that applies the documented `update-plan` migration to live `harness/plan.md` must also update `harness/gates/preflight.java` to accept the trailing cell. Until then, preflight rejects five-cell rows even though the runner tolerates them.

## History

- 2026-12-16 (FlightLog/Agent-T63, run `Agent-T63-20261216-134639`, Implementor discovery and Evaluator verification): initial.
