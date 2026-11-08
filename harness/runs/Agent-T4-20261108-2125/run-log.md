# Agent-T4 Run Log

- Ticket: Agent-T4 — Apply consolidated lesson proposals to harness guidance.
- Run: `Agent-T4-20261108-2125`.
- Starting commit: `12da7c3247c8931e5d1f1fb27726bd3cc8289952`; working tree was clean before this run.
- Preflight: `java harness/gates/preflight.java main` passed at 2026-11-08 21:25 +01:00. Branch `main`; required toolchains available.
- Plan row: set to `in-progress` before implementation dispatch; linked specification is `harness/tickets/Agent-T4.md`.
- Implementor: dispatched to `harness/roles/implementor.md` at 2026-11-08 21:26 +01:00 with Agent-T4 and the run ID; implementation-only paths are the exact ticket allowances plus narrowly required exact lesson allowlist additions in `commit-scope.java`.
- Implementor commit: `36899a33cdd2c0c1bee52ad77e3ceff3a39e4b48` (`Ticket: Agent-T4`; `Run: Agent-T4-20261108-2125`); nine changed paths recorded in `implementor-changed-paths.txt`.
- Handoff-completeness gate, first attempt: failed because the note used plain-text headings rather than exact `## What was done`, `## What was verified`, and `## What's uncertain` headings. Per workflow, return to a fresh Implementor before any Evaluator dispatch.
- Fresh Implementor dispatched at 2026-11-08 21:31 +01:00 to correct only the handoff heading syntax; implementation commit and deliverable remain unchanged.
- Fresh Implementor corrected only the handoff's three Markdown heading prefixes; the required handoff-completeness gate then passed.
- Handoff-completeness gate: pass (`java harness/gates/handoff-complete.java harness/runs/Agent-T4-20261108-2125/implementor-handoff.md`).
- Commit-scope gate: pass (`java harness/gates/commit-scope.java harness/runs/Agent-T4-20261108-2125/implementor-changed-paths.txt harness/runs/Agent-T4-20261108-2125/ticket-allowances.txt`); all nine implementation-commit paths permitted.
- Evaluator dispatched after both gates passed; verdict 1: **revise**. See `evaluator-verdict-1.md`.
- Evaluator findings: restore Agent-T4 links in all six lesson Application Status sections to the open ticket until accepted closeout; correct FL-T1 paragraph 2's citation to Orchestrator lines 17 and 35 (line 35 is archive recovery, not gate correction). The pending password-policy decision also must be recorded in this run log before closeout; no policy/runtime change.
- Fresh Implementor revision pass 2 committed `600b3b2e726b491c5f75dfc910909357926fcd3e` with the required trailers. It restores six open-ticket references and corrects the FL-T1 paragraph 2 guidance citation; changed paths are in `implementor-changed-paths-2.txt`.
- Revision handoff-completeness gate: pass (`java harness/gates/handoff-complete.java harness/runs/Agent-T4-20261108-2125/implementor-handoff-2.md`).
- Revision commit-scope gate: pass (`java harness/gates/commit-scope.java harness/runs/Agent-T4-20261108-2125/implementor-changed-paths-2.txt harness/runs/Agent-T4-20261108-2125/ticket-allowances.txt`).
- Pending product decision recorded, no change made: `harness/runs/Bug-T2-20261108-1826/implementor-handoff.md` at commit `a9195ea67c8beffdb373945f3900c2a5bf098fe8` identifies that a 100-character ASCII password accepted by the DTO can exceed BCrypt's 72-byte input limit. Markus Schabel must decide the public password policy. This remains unresolved, has no runtime or policy fix or follow-up ticket yet, and does not block this documentation-only ticket.
- Evaluator dispatched after the revision handoff and scope gates passed; verdict 2: **pass** at 2026-11-08 21:40 +01:00. See `evaluator-verdict-2.md`. The independent evaluation confirmed both first-revise corrections, all ticket acceptance criteria, application-status/proposal preservation, run-log password disposition, and required gates/fixtures. No application builds, tests, or API generation were run.
- Accepted closeout started: verify the source/destination, move the ticket, set the plan row done, change the six lesson links to the done destination, and commit all run artifacts in a separate closeout commit.
- Closeout checks: repository-local Prettier exists; `make -o install format-markdown FILES="<13 exact changed Markdown paths>"` passed and reported all 13 files unchanged. `git diff --check` and `git diff --cached --check` passed. The source ticket is absent, the done destination exists, and Git reports the ticket move as a 100% rename; the plan row is done and points to the destination; all six lesson links point to the done destination.
- Closeout: outcome `done` after Evaluator pass. The closeout commit includes the unchanged ticket move, plan row update, six lesson link updates, and this run's artifacts, separate from the two implementation commits. Its trailers are `Ticket: Agent-T4` and `Run: Agent-T4-20261108-2125`. Post-commit verification passed: the committed ticket move is `R100`, the old source is absent, the done destination exists, the committed plan row links to the destination with status done, all six lesson links target the done ticket, and the tree is clean. No application tests, builds, or API generation were required or run.

## Metrics

- Estimated tokens: approximately 22,000 (Orchestrator estimate only; actual per-model usage is unavailable inside this run).
