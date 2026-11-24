# Fail-Closed Active-Run Preflight

An active-run preflight can validate the exact permitted ledger change without proving who made it.

## What Happened

In FlightLog Agent-T44 run `Agent-T44-20261123-2159`, the Implementor introduced an explicit active dispatch mode in `harness/gates/preflight.java`; its public-command regression groups exercise exact lifecycle transitions, clean checkpoints, and unrelated or staged change denials. The Evaluator independently verified those checks and the ownership-attribution guidance in `harness/roles/orchestrator.md`.

## Takeaway

Keep clean-tree preflight as the default. Where an established active run needs a narrow ledger exception, compare the ledger against the exact permitted operation and reject unrelated dirty paths; separately establish ownership from run evidence, because the gate cannot prove authorship.

## History

- 2026-11-23 (FlightLog/Agent-T44, run `Agent-T44-20261123-2159`, Implementor discovery and Evaluator verification): initial.
