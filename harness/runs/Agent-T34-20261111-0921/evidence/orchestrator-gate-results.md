# Orchestrator gate results

Recorded at 2026-11-11T09:26:18+0100 on `ticket/Agent-T34`, with reviewed implementation commit `f0b6d9544238aedfead4069bc6c319a4bcd17b7d`.

Command: `java harness/gates/handoff-complete.java harness/runs/Agent-T34-20261111-0921/implementor-handoff.md`. Result: exit 0, `OK: handoff note complete`.

Command: `git diff --name-only f0b6d9544238aedfead4069bc6c319a4bcd17b7d^ f0b6d9544238aedfead4069bc6c319a4bcd17b7d`. Result: exactly `harness/gates/orchestrator-contract-test.py` and `harness/roles/orchestrator.md`; the run-root `changed-paths.txt` byte-matches this output.

Command: `java harness/gates/commit-scope.java harness/runs/Agent-T34-20261111-0921/changed-paths.txt harness/runs/Agent-T34-20261111-0921/evidence/ticket-allowances.txt`. Result: exit 0, `OK: commit scope clean`.

Command: `java harness/gates/commit-scope.java --self-test`. Result: exit 0; all reported fixture assertions passed, including expected rejections. The output also reports `OK: 17 Ticket Author wrapper fixtures (static configuration, not runtime validation)`.

The Implementor's handoff and evidence further record the durable 23-test Orchestrator regression, exact allowlist self-test, formatter, and staged-commit boundary verification. No gate correction or temporary scope allowance was needed.
