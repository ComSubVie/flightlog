## What was done

On retained branch `ticket/Agent-T36`, updated `harness/gates/archive-migration-test.py` to recognize only the exact complete Agent-T34 final merged-closeout record, including the trailing final-run-record sentence, and only for the authorized T34 record with outcome `done`. Updated the positive fixture to use the complete actual line and retained negative controls for changed, truncated, missing, and conflicting outcome evidence and a revise Evaluator verdict. Updated `harness/roles/archiver.md` to document the narrow contract. Commit: `20e38aa` (`Fix exact T34 closeout record parsing`). The exact committed paths match [evidence/implementation-changed-paths-3.txt](evidence/implementation-changed-paths-3.txt); check details and cumulative fixture context are in [evidence/implementation-checks-3.md](evidence/implementation-checks-3.md).

## What was verified

- `python3 harness/gates/archive-migration-test.py` — passed, 54 tests.
- `java harness/gates/commit-scope.java --self-test` — passed.
- Exact-path scope gate using the pass-3 manifest and ticket allowances — passed; the manifest exactly matches the committed two-path diff.
- Local Prettier confirmed available; `make -o install format-markdown FILES="harness/roles/archiver.md"` passed with no formatting changes.
- `git diff --check`, staged-diff check, and committed-diff whitespace check — passed.
- No live archive operation was run; no application build or SPEC change was applicable.

## What's uncertain

No human-only acceptance decision is known. The existing Orchestrator-owned `harness/plan.md` status delta remains unstaged and unchanged by this pass. Application behavior, ticket/SPEC/historical records, and live archive state were not changed.
