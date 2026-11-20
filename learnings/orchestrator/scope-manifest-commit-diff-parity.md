# Scope Manifest and Commit Diff Parity

An allowlist gate can accept a manifest that omits an actual changed path, so manifest completeness requires an independent Git comparison.

## What Happened

In FlightLog Feature-T9 run `Feature-T9-20261120-1359`, `commit-scope.java` accepted the pass-2 manifest because its listed paths were allowed, although it omitted the actual `docs/SPEC.md` commit path. Evaluator 3 identified that the gate enforces authorization, not equality with a commit diff. The Orchestrator compared the manifest against the pinned `git diff --name-only` endpoints, corrected it to all eight paths, and reran the gate successfully.

## Takeaway

Before accepting a per-pass scope gate, independently compare its changed-path manifest with the exact Git diff for that pass, then apply the allowlist. Passing an allowlist check alone does not establish that the manifest is complete.

## History

- 2026-11-20 (FlightLog/Feature-T9, run `Feature-T9-20261120-1359`, discovered by Evaluator 3 and reconciled by the Orchestrator): initial.
