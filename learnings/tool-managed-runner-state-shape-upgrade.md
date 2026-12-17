# Tool-managed runner state-shape upgrades

A ticket that changes the lifecycle runner's required state fields must accept the initial state written by the previous runner until its first pass is recorded, and keep rejecting finalized legacy state.

## What Happened

In FlightLog ticket Agent-T86, run `Agent-T86-20261217-091134`, the implementation added pass-array state (`currentPass`, `revisionTally`, `passes`) to [run-ticket.mjs](../harness/scripts/run-ticket.mjs). The run started with the previous runner's `start` command, so its `state.json` lacked those fields. The first `check` with the updated runner failed with `FAIL: tool-managed state is missing recorded passes` (retained in the run log at `2026-12-17T09:11:43+01:00`) before any pass 1 implementation commit existed.

The runner now normalizes only an initial state that has no pass fields, no implementation, no check, no closeout, no merge, and no outcome in `loadRun`. Finalized legacy single-pass state stays rejected. The test `tool-revision-cycle-preserves-existing-paths` in [run-ticket.node-test.mjs](../harness/scripts/run-ticket.node-test.mjs) exercises the initial normalization through pass 1, and `tool-revision-cycle-record-check` rejects legacy finalized state missing `passes`. Evaluator pass 1 verified the compatibility scope in `harness/runs/Agent-T86-20261217-091134/evaluation-1.md`.

## Takeaway

When a tool-managed ticket changes the runner's required `state.json` shape, make the new runner accept the initial state written by the previous runner until pass 1 is recorded; otherwise the run deadlocks before its own implementation commit. Limit normalization to an implementation-free initial state and keep rejecting legacy finalized state with a clear error, then cover both paths with tests.

## History

- 2026-12-17 (FlightLog/Agent-T86, run `Agent-T86-20261217-091134`, Implementor discovery and Evaluator pass 1 verification): initial addition.
