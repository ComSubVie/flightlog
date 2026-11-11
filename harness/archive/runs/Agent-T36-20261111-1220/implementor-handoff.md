## What was done

Committed `c85bbbdb0f9a9570f4fa2129bd1e395d2cc24e99` on `ticket/Agent-T36`. Updated only `harness/gates/archive-migration-test.py` and `harness/roles/archiver.md` to accept the actual T34/T35 outcome and verdict formats without relaxing normal eligibility, reject dangling run/lesson destination collisions, validate manifest dispositions against lesson Application Status, and strengthen the disposable fixtures for fail-before-write and byte/hash preservation. The exact changed-path manifest is [evidence/implementation-changed-paths.txt](evidence/implementation-changed-paths.txt), checked against the ticket allowances in [evidence/ticket-allowances.txt](evidence/ticket-allowances.txt). Detailed results are in [evidence/implementation-checks.md](evidence/implementation-checks.md). No live archive operation or SPEC change was performed.

## What was verified

- `python3 harness/gates/archive-migration-test.py` — passed, 54 tests.
- `java harness/gates/commit-scope.java --self-test` — passed, 183 scope fixtures and 17 chained wrapper fixtures.
- Exact-path scope gate using the changed-path manifest and ticket allowances — passed.
- `make -o install format-markdown FILES="harness/roles/archiver.md"` — passed; Prettier reported unchanged.
- `git diff --check` — passed.
- `java harness/gates/handoff-complete.java harness/runs/Agent-T36-20261111-1220/implementor-handoff.md` — passed.
- Commit `c85bbbd` contains only the two authorized implementation paths. The Orchestrator-owned `harness/plan.md` lifecycle delta remains unstaged.

## What's uncertain

No human-only acceptance decision is known, and no acceptance decision was made. No live archival, historical-record edit, application build, or API generation was performed; application checks are not required for this harness-only ticket.
