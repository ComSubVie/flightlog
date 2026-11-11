## What was done

Fixed runtime-report traversal and normalized-path escapes in `harness/gates/archive-migration-test.py`: report destinations must be direct children of the named active run's exact `evidence/` directory, with canonical path confinement and symlink rejection. Added disposable negative fixtures for `..` traversal and a symlinked evidence directory. Committed as `1878953ea23b6aed2e97cfd4d42582151197fe2f` on `ticket/Agent-T36`. Verification detail: [evidence/implementation-checks-2.md](evidence/implementation-checks-2.md); exact changed-path declaration: [evidence/implementation-changed-paths-2.txt](evidence/implementation-changed-paths-2.txt).

## What was verified

- `python3 harness/gates/archive-migration-test.py` — passed, all 50 tests.
- `java harness/gates/commit-scope.java --self-test` and the exact changed-path scope gate — passed.
- Repository-local Markdown formatter on `harness/roles/archiver.md` — passed, unchanged.
- `git diff --check`, `git diff --cached --check`, and `python3 -m py_compile harness/gates/archive-migration-test.py` — passed.
- Reviewed the full staged diff; only `harness/gates/archive-migration-test.py` was committed.

## What's uncertain

No live archive operation was run; the ticket requires disposable-repository verification only. The Orchestrator-owned `harness/plan.md` lifecycle edit remains unstaged and excluded. An untracked `harness/gates/__pycache__/` entry remains for Orchestrator-directed cleanup. No acceptance verdict or closeout was performed.
