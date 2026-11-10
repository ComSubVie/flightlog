# Bug-T6 run log

- Ticket: Bug-T6 — Reject passwords over the BCrypt byte limit.
- Specification: `harness/tickets/Bug-T6.md`.
- Target branch: `main`.
- Preflight: passed on clean `main` at `c6b3eb09fcbd4870be8a5a6e3fde2970efa99a2f` at 2026-11-08 21:54 +01:00 using `java harness/gates/preflight.java main`.
- Implementor dispatched at 2026-11-08 21:54 +01:00; returned deliverable commit `4d75ad93f428a4e2ac0a47f7df9a4bbace59cac5` at 21:58 +01:00 and handoff `harness/runs/Bug-T6-20261108-2154/implementor-handoff.md`.
- Implementor reported all backend and frontend ticket checks passing, reviewed generated OpenAPI (ignored), formatted Markdown, and passed `git diff --check`.
- Handoff-complete gate: passed at 2026-11-08 21:59 +01:00.
- Commit-scope gate: passed at 2026-11-08 21:59 +01:00 using the exact ticket allowances.
- Evaluator dispatched at 2026-11-08 21:59 +01:00.
- Evaluator verdict 1: revise at 2026-11-08 22:02 +01:00. Finding: `AdminSeeder.run` applies the byte limit only to nonblank values; an over-limit all-whitespace configured password bypasses validation and silently skips seeding. Requested correction: validate byte limit before blank handling and test pre-encoder/repository failure.
- Fresh Implementor cycle 1: dispatched after verdict 1; correction committed as `def2169cc0fb4b643bc67031859675a93ad477fa` at 2026-11-08 22:03 +01:00. Handoff: `harness/runs/Bug-T6-20261108-2154/implementor-handoff-2.md`. Reported all backend/frontend checks passed and `git diff --check` passed.
- Handoff-complete gate for cycle 1: passed at 2026-11-08 22:04 +01:00.
- Commit-scope gate for cycle 1: passed at 2026-11-08 22:04 +01:00 using the exact ticket allowances.
- Evaluator cycle 1 dispatched at 2026-11-08 22:04 +01:00; passed at 22:07 +01:00 after evaluating the cumulative diff and re-running ticket checks.
- Evaluator verdicts: revise (1), pass (2); no unresolved out-of-scope finding or product decision.
- Archive: source `harness/tickets/Bug-T6.md` SHA-256 before move `9e8820898ab02c0e1e3fe5f58442c39c34cd58f465e1f982a3b0ed24cef0b610`; destination prechecked absent. Plan row updated to the done path and status `done`. Existing legacy FL aliases in `harness/plan.md` already resolve to completed specifications; Bug-T6 has no legacy FL alias to remap.
- Pre-closeout checks: local Prettier confirmed available; `make -o install format-markdown` on the exact Markdown paths reported all unchanged; `git diff --check` and `git diff --cached --check` passed. Archive destination SHA-256 matches the pre-move source.
- Outcome: done.

## Metrics

- Estimated tokens (Orchestrator estimate): approximately 11,000; actual per-model usage is available only in the launcher output after process exit.
