# Coordinator gates before evaluation

System-clock captures: 2026-11-11T15:35:20+0100 and 2026-11-11T15:35:54+0100. All commands executed from the repository root, against implementation commit `6c7b9dcf93256f4b84e52eb467d4b519239f977d`, without diagnostic overrides.

- `java harness/gates/handoff-complete.java harness/runs/Agent-T38-20261111-1527/implementor-handoff-1.md`: exit 0, `OK: handoff note complete`.
- `java harness/gates/commit-scope.java harness/runs/Agent-T38-20261111-1527/changed-paths-1.txt harness/runs/Agent-T38-20261111-1527/ticket-allowances.txt`: exit 0, `OK: commit scope clean`.
- Python assertion compared the changed-path manifest byte-for-byte with `git diff --name-only 6c7b9dcf93256f4b84e52eb467d4b519239f977d^ 6c7b9dcf93256f4b84e52eb467d4b519239f977d`: pass. Paths are exactly `harness/gates/orchestrator-contract-test.py` and `harness/roles/orchestrator.md`.
- `python3 harness/gates/orchestrator-contract-test.py`: exit 0, 24 tests in 0.339s, OK.
- `git diff --check`: exit 0, no whitespace diagnostics.
- `git diff --cached --name-only`: empty. `git diff -- harness/plan.md` changes only Agent-T38's failed to in-progress lifecycle status. The lifecycle delta is not part of implementation.

The role's actual editing method is recorded in its handoff. It reported no exposed editor and used bash/Python rather than the specified editor. This is a procedural exception, not evidence that the editor-first instruction was fulfilled. The Orchestrator has not authorized repeating that workaround. Independent evaluation receives this limitation and the actual committed change; it must not claim runtime compliance from static checks.
