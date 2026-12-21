# Isolate TMPDIR for os.tmpdir Cache Tests

Runner tests for an `os.tmpdir()` cache need a fresh `TMPDIR` per test that stays the same across the CLI processes in that test.

## What Happened

In FlightLog Optimization-T2 (run `Optimization-T2-20261221-1447`), the Implementor added seven compile-cache scenarios to [run-ticket.node-test.mjs](../harness/scripts/run-ticket.node-test.mjs) with `gateTempRoot` at line 137. Each test creates its own temporary root and sets `TMPDIR` to that same value for every separate CLI process it spawns. This keeps compile counts, cache entries, and leftover temporary-artifact checks isolated from other test files that run concurrently in their own processes. The tests never clear or delete the shared host cache directory. All seven scenarios pass in `harness/runs/Optimization-T2-20261221-1447/check-2/01-profile-1.log` exit 0, and the Evaluator pass 1 verified the technique in `harness/runs/Optimization-T2-20261221-1447/evaluation-1.md`.

## Takeaway

For runner tests of a cache stored under `os.tmpdir()`, set a unique `TMPDIR` in every spawned CLI process of that test and keep the same value across the separate invocations the test compares. Do not delete or clear the shared cache directory. This gives each test its own cache root and temporary compile artifacts without interfering with concurrently running test files. A cache-sharing test still needs identical gate source bytes and identical runtime identity across its processes.

## History

- 2026-12-21 (FlightLog/Optimization-T2, run `Optimization-T2-20261221-1447`, Implementor candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
