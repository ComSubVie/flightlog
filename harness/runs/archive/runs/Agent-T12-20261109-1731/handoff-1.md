## What was done

Updated the Orchestrator, Implementor, Evaluator, Learner, and Archiver role contracts to store one-off ticket-run supporting runtime artifacts in each run's `evidence/` folder, keep canonical records and deliverables at established paths, cite and review referenced evidence, redact sensitive data, and preserve recursive evidence during archival. Committed as `23bbc8d2d6cab0ece1efceb1928f3fa63abe586c`.

## What was verified

Formatted the five changed Markdown files with `make -o install format-markdown FILES="harness/roles/orchestrator.md harness/roles/implementor.md harness/roles/evaluator.md harness/roles/learner.md harness/roles/archiver.md"`; Prettier reported all unchanged. `git diff --check` passed. Reviewed all five contracts and confirmed existing Archiver whole-folder inventory, hash, and link-verification safeguards remain intact. A representative temporary run fixture confirmed canonical records stay at the run root and `evidence/browser-trace.txt` resolves before and after moving the complete run folder into an archive path. The commit contains only the five role contracts.

## What's uncertain

No unresolved uncertainties. No application or Compliance artifact organization was changed, and no runtime evidence requiring retention was produced during this documentation-only change.
