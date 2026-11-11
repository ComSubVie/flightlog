# Agent-T36 implementation check record

Commands were run from the repository root.

- `python3 harness/gates/archive-migration-test.py` — passed; 48 existing and new tests passed in 40.422 seconds. The owner-exception fixtures use disposable repositories and include planning, execution, rollback, exact mapping counts, and ordinary link rebases.
- `java harness/gates/commit-scope.java --self-test` — passed; the gate's built-in declared and undeclared path cases passed.
- `java harness/gates/commit-scope.java harness/runs/Agent-T36-20261111-1117/evidence/implementation-changed-paths.txt harness/runs/Agent-T36-20261111-1117/evidence/ticket-allowances.txt` — passed; only the declared implementation paths were checked.
- `make -o install format-markdown FILES="harness/roles/archiver.md"` — passed; repository-local Prettier reported the file unchanged.
- `git diff --check` — passed before staging; `git diff --cached --check` — passed after staging.

The changed-path manifest is `implementation-changed-paths.txt`. The ticket-provided allowance manifest was read but not modified.
