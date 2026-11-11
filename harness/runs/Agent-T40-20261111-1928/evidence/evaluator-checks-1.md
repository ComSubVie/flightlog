# Evaluator checks, invocation 1

- Command: `java harness/gates/commit-scope.java --self-test` (repository root).
- Result: exit 0. Output summary: `OK: 187 commit-scope fixtures`; `OK: 17 Ticket Author wrapper fixtures (static configuration, not runtime validation)`. The three focused fixtures passed: exact handoff path declared (expected/got 0), same path undeclared (expected/got 1), and neighboring path with only the exact declaration (expected/got 1).
- Inspection: each fixture creates changed-path and allowance files in a temporary directory outside the worktree, calls `evaluate`, and asserts the resulting status against the expected status. `evaluate` requires a declared value both be in `DECLARABLE_PATHS` and exactly equal the changed path; undeclared or neighboring paths fail.
- Command: `java harness/gates/handoff-complete.java harness/runs/Agent-T40-20261111-1928/implementor-handoff.md`. Result: exit 0; `OK: handoff note complete`.
- Command: `git diff --check 8d82acd569fdc4f5605305d0e984f1bd4afa539e^ 8d82acd569fdc4f5605305d0e984f1bd4afa539e`. Result: exit 0; no whitespace diagnostics.
