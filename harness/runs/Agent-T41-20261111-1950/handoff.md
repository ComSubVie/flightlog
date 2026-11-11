## What was done

Updated the archive-evidence assertions and Learner archive-path controls in `harness/gates/evaluator-evidence-test.py` and `harness/gates/lesson-application-test.py`. Committed as `e05591a4bff44c128816591894db18b551f93998`. Final repository-root suite outputs and settings: [evidence/postchange-evaluator-evidence.txt](evidence/postchange-evaluator-evidence.txt) and [evidence/postchange-lesson-application.txt](evidence/postchange-lesson-application.txt). Protected-input hash comparison: [evidence/postchange-historical-input-hashes.txt](evidence/postchange-historical-input-hashes.txt). Exact committed-path and preserved-plan review: [evidence/postchange-path-review.txt](evidence/postchange-path-review.txt).

## What was verified

`PYTHONDONTWRITEBYTECODE=1 python3 harness/gates/evaluator-evidence-test.py` passed (21 tests); `PYTHONDONTWRITEBYTECODE=1 python3 harness/gates/lesson-application-test.py` passed with its history, negative-path, synthetic closeout, and completion-state scenarios. All 26 historical/source hashes match the baseline manifest. `git diff --check` and committed diff whitespace check passed; the commit contains only the two authorized test files. `java harness/gates/handoff-complete.java harness/runs/Agent-T41-20261111-1950/handoff.md` passed: [evidence/postchange-handoff-gate.txt](evidence/postchange-handoff-gate.txt). The Orchestrator's `in-progress` plan delta remains unstaged.

## What's uncertain

These are static role-contract tests and synthetic fixtures, not proof of live-agent compliance. The source lesson's Application Status remains untouched for accepted closeout. No unrelated archive migration, historical edit, or Agent-T36 limitation was addressed.
