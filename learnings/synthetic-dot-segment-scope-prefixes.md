# Synthetic Dot-Segment Paths Can Match Scope Prefixes

A lexical path-prefix allowlist can accept a synthetic `..` path, without showing that Git emits it or that a real commit bypasses the surrounding controls.

## What Happened

In FlightLog Compliance-03 run `Compliance-03-20261202-0004`, the Auditor's C061 probe supplied `backend/src/../../README.md` to `harness/gates/commit-scope.java` and received `OK: commit scope clean` (exit 0). The gate checks `String.startsWith(prefix)` for built-in prefixes (`harness/gates/commit-scope.java:152,159-163`). The Evaluator independently verified this synthetic-input result. The Orchestrator contract separately requires comparing the complete pinned Git diff with the changed-path list (`harness/roles/orchestrator.md:73`). This evidence does not establish that Git emits the synthetic path or demonstrate an end-to-end committed bypass.

## Takeaway

Test lexical path allowlists with dot-segment inputs, but keep a synthetic gate result distinct from paths actually returned by Git. Retain the independent pinned diff comparison; do not infer real-commit exploitability or prescribe a policy remedy from this probe. Agent-T52 leaves remedy selection to the owner.

## History

- 2026-12-02 (FlightLog/Compliance-03, run `Compliance-03-20261202-0004`, Auditor discovery and Evaluator verification): initial.
