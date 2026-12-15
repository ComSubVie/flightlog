# Formatter Stubs and Side-Effect Markers in Runner Tests

Runner tests for read-only formatting guards need a deterministic formatter stub and an ignored marker path for command non-execution.

## What Happened

In FlightLog ticket Agent-T73 run `Agent-T73-20261215-112115`, temporary-repository tests in [run-ticket.node-test.mjs](../harness/scripts/run-ticket.node-test.mjs) provided a passthrough stub at `frontend/node_modules/.bin/prettier`; the unformatted-topic case replaced it with a script that outputs different bytes. Profile checks wrote a marker at `harness/runs/profile-command-ran`, under the fixture's ignored `harness/runs/` path, so the marker proves the profile command did not run without changing the checked fingerprint. Evaluator pass 1 accepted the implementation in `harness/runs/Agent-T73-20261215-112115/evaluation-1.md`.

## Takeaway

For runner tests of read-only formatting guards, stub the formatter executable to control stdin-to-stdout output deterministically and place side-effect markers in an ignored run path so marker files do not alter repository fingerprints.

## History

- 2026-12-15 (FlightLog/Agent-T73, run `Agent-T73-20261215-112115`, Implementor and Evaluator pass 1): initial.
