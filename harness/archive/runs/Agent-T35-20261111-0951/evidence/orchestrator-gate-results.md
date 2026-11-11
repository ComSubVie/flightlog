# Orchestrator gate results

Reviewed implementation commit: `578e1d4c49ac95aaf6ef9358461372c18b3c0a81` on `ticket/Agent-T35`.

The Orchestrator independently confirmed `git diff-tree --no-commit-id --name-only -r 578e1d4c49ac95aaf6ef9358461372c18b3c0a81` returned exactly `harness/gates/archive-migration-test.py` and `harness/roles/archiver.md`. The output byte-matches `changed-paths.txt`.

`java harness/gates/handoff-complete.java harness/runs/Agent-T35-20261111-0951/implementor-handoff.md` exited 0 with `OK: handoff note complete`.

`java harness/gates/commit-scope.java harness/runs/Agent-T35-20261111-0951/changed-paths.txt harness/runs/Agent-T35-20261111-0951/evidence/ticket-allowances.txt` exited 0 with `OK: commit scope clean`.

The commit stat contained only the two implementation files. `git show --format= --name-only 578e1d4c49ac95aaf6ef9358461372c18b3c0a81 -- harness/plan.md` returned no paths. The worktree has only the Orchestrator-owned `harness/plan.md` status delta and the active run folder uncommitted; the lifecycle delta remains outside the implementation commit and was not staged.
