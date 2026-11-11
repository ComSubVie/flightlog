# Orchestrator gate results

- Handoff gate command: `java harness/gates/handoff-complete.java harness/runs/Agent-T40-20261111-1928/implementor-handoff.md`
- Handoff gate result: exit 0; `OK: handoff note complete`.
- Implementor commit: `8d82acd569fdc4f5605305d0e984f1bd4afa539e`.
- Changed-path manifest was captured from `git diff --name-only 8d82acd569fdc4f5605305d0e984f1bd4afa539e^ 8d82acd569fdc4f5605305d0e984f1bd4afa539e`; its sole path is `harness/gates/commit-scope.java`.
- Ticket-allowance manifest contains only the exact path declared by Agent-T40: `harness/gates/commit-scope.java`.
- Commit-scope command: `java harness/gates/commit-scope.java harness/runs/Agent-T40-20261111-1928/implementor-changed-paths.txt harness/runs/Agent-T40-20261111-1928/ticket-allowances.txt`
- Commit-scope result: exit 0; `OK: commit scope clean`.
