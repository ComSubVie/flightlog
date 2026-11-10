# Agent-T30 verification evidence

All commands below ran from the repository root after formatting `harness/roles/orchestrator.md`.

## Mechanical checks

- `python3 harness/gates/orchestrator-contract-test.py` — passed, 15 tests. Named cases cover T16 branch setup, preflight/ticket/scope stops, plan snapshots, dispatch and heartbeat order, decision stops, artifact provenance, temporary allowance lifetime, prescribed check identity, continuation snapshots, closeout recovery, token metrics, and the static-versus-live limitation.
- `python3 harness/gates/human-acceptance-test.py` — passed, 10 tests. Cases cover unresolved decisions before dispatch, preservation of completed records, decision-bearing and verification-only continuations, actionable defects, human gaps, and refusal/terminal handling.
- `python3 harness/gates/evaluator-evidence-test.py` — passed, 20 tests. Cases cover dispatch-before-outcome, exact artifact identity, verbatim fallback after a reported write limitation, actual temporary run-folder inventory matching, incomplete/missing verdicts, and the pre-existing independent invocation/evidence-retention assertions.
- `java harness/gates/commit-scope.java --self-test` — passed, 165 scope fixtures and 17 Ticket Author wrapper fixtures. The new Orchestrator test path passes only as an exact declared file; undeclared, neighboring, and directory-prefix paths fail.
- `java harness/gates/commit-scope.java harness/runs/Agent-T30-20261110-1248/evidence/changed-paths.txt harness/runs/Agent-T30-20261110-1248/evidence/ticket-allowances.txt` — passed with `OK: commit scope clean`; the changed-path manifest contains only the five intended implementation files, and the allowance list is copied from Agent-T30's exact declarations.
- `git diff --check` — passed.
- `test -x frontend/node_modules/.bin/prettier` — passed. `make -o install format-markdown FILES="harness/roles/orchestrator.md"` ran from the repository root and reported the exact role file unchanged.

## Limits

These are static contract tests and source checks, not a live Orchestrator dispatch or runtime-compliance demonstration. No application build, application test suite, Checkstyle, API generation, or runtime dispatch was required or claimed for this harness-only ticket.
