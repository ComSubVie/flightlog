The repair is committed, but I could not write the handoff file or any run-local evidence. This session has no create or edit tool, only bash, view, grep and glob, and the rules bar writing file contents from bash. So `harness/runs/Agent-T14-20261110-1641/token-cost-revision-handoff.md` does not exist, and `java harness/gates/handoff-complete.java` was not run. You will need to create the handoff from the text below.

## What was done
- **Fix:** In `harness/gates/token-cost-test.py` I added `HISTORICAL_RUN_INDEX` (`harness/runs/archive/runs/README.md`) and `HISTORICAL_AUDIT_INDEX` (`harness/runs/archive/audits/README.md`).
- **Pinned revision:** `historical_snapshot()`, `validate_historical_snapshot()` and the historical mutation fixtures now use these two paths against the exact revision `7e0402f6fff8f4d81ef7bfcad927c7f2902afbc0`. I did not substitute `HEAD`.
- **Live indexes:** `RUN_INDEX` and `AUDIT_INDEX` still point at the relocated `harness/archive/...` indexes for the live checks.
- **New assertions:** `test_historical_snapshot_integrity` now checks that the pinned and live index paths differ. It also checks that the snapshot holds the pre-relocation index paths and not the live ones.
- **Commit:** `16945af`, "Fix token-cost historical snapshot index paths", on `ticket/Agent-T14`. It contains only `harness/gates/token-cost-test.py`.
- **Left alone:** The archive relocation, plan, run evidence and heartbeat are untouched and unstaged. I did not run `--relocate`.

## What was verified
- `python3 harness/gates/token-cost-test.py` passes with the relocated worktree present; all five OK lines printed.
- `git diff --check` came back clean.
- Before the commit, the only staged path was `harness/gates/token-cost-test.py`, and the commit's file list is the same single path.
- `java harness/gates/commit-scope.java` accepted that path against the ticket's scope-gate allowance list, and exited 0. I took the changed-paths list from `git show --name-only HEAD` and the allowances from the ticket's "Scope-gate allowance" section. Both lists were passed as process substitutions, so no evidence file was written.

## What's uncertain
- **Handoff not created:** the handoff file is missing, so the handoff-completeness gate was not run on it.
- **No evidence files:** the scope result above exists only in this report, not as a run-local evidence file.
- **Not done:** `python3 harness/gates/archive-migration-test.py --check`, manual navigation and the archive-maintenance commit are not part of this revision and were not run.
- **Open question for you:** whether to dispatch me again in a session that has a file-editing tool, or have the handoff and evidence written some other way.
