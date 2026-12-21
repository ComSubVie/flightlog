# Parallel Test Files Inflate Measured Durations

Cross-file process contention can raise per-test durations several times above the baseline even when wall-clock time drops, so report wall-clock and pooled durations together.

## What Happened

In FlightLog Optimization-T1 (run `Optimization-T1-20261221-1354`), the eight split `node:test` files ran in one invocation on an 8-core host. The retained serial baseline `harness/runs/Agent-T95-20261221-1103/check-2/01-profile-1.log` recorded `duration_ms 1018859.395584` (1018.9 s) and a summed test duration of 1016.8 s. The fresh parallel check log `harness/runs/Optimization-T1-20261221-1354/check-2/01-profile-1.log` exit 0 recorded `duration_ms 657140.927458` (657.1 s) and pooled test durations of 3828.1 s, while the Implementor check log `harness/runs/Optimization-T1-20261221-1354/check-1/02-profile-1.log` exit 0 recorded 687.8 s wall-clock and 3967.8 s pooled. Each scenario spawns Node and Java subprocesses, so concurrent files compete for CPU and per-test timings grow. The Evaluator pass 1 verified these values in `harness/runs/Optimization-T1-20261221-1354/evaluation-1.md`.

## Takeaway

When you judge whether parallel test files improved a suite, report the wall-clock time, the pooled per-test durations from the same log, and the machine's available parallelism. A pooled duration much larger than wall-clock time shows cross-file overlap, but it also means that balanced baseline duration sums are not expected parallel runtimes. Do not set a fixed timing threshold that could fail on a slower or busier machine.

## History

- 2026-12-21 (FlightLog/Optimization-T1, run `Optimization-T1-20261221-1354`, Implementor candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
