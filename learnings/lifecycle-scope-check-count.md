# Lifecycle Scope-Check Count

The lightweight end-to-end lifecycle calls `gateScope` four times (start, check, commit, closeout), so gate-call totals use four scope checks, not three.

## What Happened

In FlightLog Optimization-T3 run `Optimization-T3-20261221-1508`, the ticket estimated that the lightweight end-to-end test would drop from 15 to at most 6 commit-scope calls. The retained measurements in `harness/runs/Optimization-T3-20261221-1508/evidence/before-lightweight-java.log` and `after-lightweight-java.log` show the baseline decomposed as 5 (start) + 3 (check) + 3 (commit) + 4 (closeout) = 15 and the after state as 2 + 2 + 2 + 2 = 8. The multi-path `start` check dropped from 5 to 2 calls in `evidence/before-multi-path.json` and `after-multi-path.json`. Evaluator pass 1 verified the decomposition against the logs and found no gate defect.

## Takeaway

When comparing scope-check counts against an estimate, decompose the flow per command and count every `gateScope` call, including the commit-time check. State an estimate mismatch with the per-command decomposition instead of treating it as a gate defect; do not impose a fixed timing threshold, and report wall-clock samples with their noise.

## History

- 2026-12-21 (FlightLog/Optimization-T3, run `Optimization-T3-20261221-1508`, Implementor pass 1 candidate, verified by Evaluator pass 1): initial addition.
