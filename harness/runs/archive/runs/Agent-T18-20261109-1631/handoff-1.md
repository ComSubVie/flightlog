## What was done

Updated the Orchestrator, Evaluator, Learner, and Archiver contracts for distinct, linked, numbered full-response evidence, including explicit handling of partial or unavailable responses. Added `harness/gates/evaluator-evidence-test.py` with contract, representative invocation/continuation, failure-case, and archived-evidence regression fixtures, and declared only the exact new role and test paths. Implementation commit: `6e84791dea0b4f738d5e1bd1b83b92ca13a25210`.

## What was verified

`python3 harness/gates/evaluator-evidence-test.py` passed (5 tests). `java harness/gates/commit-scope.java --self-test` passed. The exact changed-path scope gate passed for the six committed implementation paths, and neighboring paths were rejected. `make -o install format-markdown FILES="harness/roles/orchestrator.md harness/roles/evaluator.md harness/roles/learner.md harness/roles/archiver.md"` completed with all files unchanged. `git diff --check` and `git diff --cached --check` passed.

An initial regression run failed because the negative failure-outcome fixture had an invalid log line; the fixture was corrected and the final full test command passed. Application checks were not run because the ticket changes only harness contracts and gates.

## What's uncertain

No implementation uncertainty remains. Historical evidence was inspected but not edited or migrated. The Orchestrator-owned in-progress plan change and run log/heartbeat were left untouched; closeout remains with the Orchestrator.
