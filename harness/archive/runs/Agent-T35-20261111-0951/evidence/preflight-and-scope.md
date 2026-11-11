# Preflight and scope readiness

The clean-main preflight ran from the repository root using `java harness/gates/preflight.java main` and exited 0 with `OK: preflight clean; backend and frontend toolchains available`. The worktree was clean on `main` at entry.

The unique Agent-T35 row in `harness/plan.md` links to `harness/tickets/Agent-T35.md`. The authoritative ticket identifies two implementation deliverables: `harness/roles/archiver.md` and `harness/gates/archive-migration-test.py`. The `commit-scope.java` exact declarable set includes both paths. The ticket's additional exact lifecycle/lesson paths are `harness/plan.md`, `harness/tickets/Agent-T35.md`, `harness/tickets/done/Agent-T35.md`, and `harness/lessons/lesson-Agent-T14-20261110-1805.md`; the gate explicitly declares `harness/plan.md`, while the remaining paths match its exact ticket and lesson declarable patterns. No allowance is inferred or widened.

The ticket's provenance is Proposal 2 of `harness/lessons/lesson-Agent-T14-20261110-1805.md`. The lesson identifies the current owning document as `harness/roles/archiver.md`, which is an implementation deliverable. Its source is active and contains no separate active lesson index to update.

The prior attempt's exact scope-failure evidence was not available: no `harness/runs/Agent-T35` record was present and `git log --all --grep='Agent-T35'` returned no matching commit. The missing run-log allowance was therefore not treated as an implementation-scope defect. Canonical run logs are workflow artifacts; they are not listed as implementation deliverables and were not added to ticket scope or the gate's declarable set. Existing active run records are tracked repository files and are retained under the normal run workflow.

The current checkout had no local `ticket/Agent-T35` branch and no configured remote. The exact starting commit was `e7ce69267a252da4ba847d094fe3cd3dd43f2d34`. The canonical branch was created from that commit and verified at the same HEAD. The ticket specifies no pre-implementation behavior baseline or manual verification.

`java harness/gates/commit-scope.java --self-test` exited 0 before branch creation. Its exact-path fixture included the gate's declared-path checks; no changes were made to the gate's declarable set.

The supplied request clock was `2026-11-11T09:51:32+0100`; the run ID retained that minute. The ticket-branch checkout reflog entry is `2026-11-11T09:53:50+0100`, and the active run-folder filesystem birth time is `2026-11-11T09:54:17+0100`. The run ID therefore predates actual folder creation; it is retained because all role artifacts and the complete Evaluator response identify that canonical run path. No timestamp or identity was silently rewritten.
