# Run-log outcome marker conflict

`tool-record-check` must reject a run-log `Outcome: done` marker when the run state is not merged with outcome done, not only the reverse direction.

## What Happened

In FlightLog ticket Agent-T86, run `Agent-T86-20261217-091134`, the `toolRecordCheck` function in [run-ticket.mjs](../harness/scripts/run-ticket.mjs) validated a completed run by checking that a merged state or done outcome has the matching log marker, but it did not reject a log `Outcome: done` line against a committed, non-merged state. Writing the required conflicting-done-outcome scenario in `tool-revision-cycle-record-check` exposed the gap; the implementation added a direct guard that rejects `Outcome: done` in the log unless `status === "merged"` and `outcome === "done"`. Evaluator pass 2 verified the guard and the test in `evaluation-2.md` and `check-5/05-profile-1.log`.

## Takeaway

When a record checker accepts an outcome marker only through a state branch, add a direct conflict check for the run-log marker against non-final state, and test both directions: final state needing the marker and non-final state forbidding it.

## History

- 2026-12-17 (FlightLog/Agent-T86, run `Agent-T86-20261217-091134`, Implementor discovery and Evaluator pass 2 verification): initial addition.
