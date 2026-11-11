# Agent-T36 implementation checks — revision pass 3

## Context and scope

Repository-root invocations on retained branch `ticket/Agent-T36`, entry HEAD `1878953ea23b6aed2e97cfd4d42582151197fe2f`; starting main remains `d88053355b6a3955254c27ae2ef84acde5b7bad0`. Read the complete ticket, Implementor contract, root guidance, Archiver contract, pass-2 handoff, and both Evaluator responses. The unique plan index row maps Agent-T36 to its supplied ticket and has valid `in-progress` status; its Orchestrator-owned unstaged edit is excluded.

Only `harness/gates/archive-migration-test.py` is changed in this revision. The unchanged Archiver contract already requires fail-closed preflight before report writes and moves. No application surface, SPEC, third-party dependency, or API changed; the ticket exempts harness-only changes from application checks and prescribes no separate deprecation diagnostic.

## Fix and disposable negative fixture

`archive_exception_manifest` now rejects symlinked report-path ancestors, requires canonical parent/destination confinement to the exact intended report directory, and checks destination collisions with `lexists`, including dangling symlinks. `execute_archive_exception` already re-runs that preflight before any write.

`OwnerExceptionArchiveFixtures.test_exception_report_symlink_directory_rejects_before_any_write` first produces a valid reviewed batch, then replaces `harness/runs/archive` with a symlink to a separate disposable directory outside the fixture repository. A preserved external marker and valid active-run runtime-report directory isolate the rejection predicate from missing-directory or missing-evidence failures. Both fresh planning and execution with the previously reviewed batch must raise the specific symlink error. Each subcase compares all fixture files, directories, and raw Git-index bytes; compares external contents; verifies the symlink remains unchanged; and asserts neither the external owner-exception report nor runtime report exists. This covers sources, destinations, both archive indexes, reports, and Git index without moving live records.

## Commands and results

All commands below ran from the repository root.

- Focused run: `python3 -B -c 'import runpy, unittest; m = runpy.run_path("harness/gates/archive-migration-test.py", run_name="archive_test_module"); suite = unittest.TestSuite([m["OwnerExceptionArchiveFixtures"]("test_exception_report_symlink_directory_rejects_before_any_write")]); result = unittest.TextTestRunner(verbosity=2).run(suite); raise SystemExit(not result.wasSuccessful())'` — passed, 1 test in 1.705 seconds.
- `python3 harness/gates/archive-migration-test.py` — passed, all 51 tests in 45.391 seconds, including the new fixture and existing traversal, normal eligibility, preservation, exact repair, and rollback fixtures.
- `java harness/gates/commit-scope.java --self-test` — passed; built-in declared/undeclared and neighboring-path fixtures passed.
- `java harness/gates/commit-scope.java harness/runs/Agent-T36-20261111-1117/evidence/implementation-changed-paths-3.txt harness/runs/Agent-T36-20261111-1117/evidence/ticket-allowances.txt` — passed, `OK: commit scope clean`. Exact declaration: [implementation-changed-paths-3.txt](implementation-changed-paths-3.txt); unchanged owner allowances: [ticket-allowances.txt](ticket-allowances.txt).
- Confirmed `frontend/node_modules/.bin/prettier` exists; inspected `Makefile` to verify explicit-path formatting and dependency preparation bypass. `make -o install format-markdown FILES="harness/roles/archiver.md"` — passed, unchanged.
- `git diff --check` and `git diff --cached --check` — passed, no whitespace diagnostics.
- `make -o install format-markdown FILES="harness/runs/Agent-T36-20261111-1117/implementor-handoff-3.md harness/runs/Agent-T36-20261111-1117/evidence/implementation-checks-3.md"` — passed, both new notes unchanged.
- `java harness/gates/handoff-complete.java harness/runs/Agent-T36-20261111-1117/implementor-handoff-3.md` — passed, `OK: handoff note complete`.
- `git diff HEAD^ HEAD --check` — passed for the committed revision.

## Commit review and limitations

Reviewed the complete staged diff before committing; the sole staged path exactly matched the changed-path declaration. Committed as `a80651cf8dd020cf264c9b241c8b54b6720576af` on `ticket/Agent-T36` (44 insertions, 2 deletions, one file). Post-commit status shows only the Orchestrator-owned unstaged `harness/plan.md` and the untracked active run folder; the Git index is empty. Post-commit whitespace checks passed.

No live archive operation, historical record edit, earlier artifact modification, acceptance verdict, or closeout was performed. No bytecode-writing syntax check was run. Supporting artifacts for this pass remain outside the implementation commit.
