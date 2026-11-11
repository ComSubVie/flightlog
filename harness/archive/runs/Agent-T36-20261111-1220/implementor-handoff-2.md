## What was done

On retained branch `ticket/Agent-T36`, updated `harness/gates/archive-migration-test.py` to recognize T34's exact final merged-closeout sentence only for the named T34 run, enforce matching outcome evidence, and reject conflicting or missing outcome evidence. Updated `harness/roles/archiver.md` to document that narrow form. The disposable fixture now uses the actual sentence and negative controls for changed, missing, and conflicting evidence. Commit: `c2c58290a8a8a88bdc7e9647439bcd2c5e68de38`. The exact committed paths are listed in [evidence/implementation-changed-paths-2.txt](evidence/implementation-changed-paths-2.txt); check details and fixture context are in [evidence/implementation-checks-2.md](evidence/implementation-checks-2.md).

## What was verified

- `python3 harness/gates/archive-migration-test.py` — passed, 54 tests.
- `java harness/gates/commit-scope.java --self-test` — passed.
- Exact-path scope gate using the pass-2 manifest and ticket allowances — passed; the manifest matches the commit's two paths.
- `make -o install format-markdown FILES="harness/roles/archiver.md"` — passed; local Prettier made no changes.
- `git diff --check` — passed.
- No live archive operation was run; `harness/plan.md` remains the pre-existing Orchestrator-owned unstaged delta.

## What's uncertain

No human-only decision is identified. This pass addresses the recorded-outcome parsing gap only; it does not perform or claim the live archive operation. Application checks and SPEC changes are not applicable to these harness-only changes.
