## What was done

Updated `harness/roles/evaluator.md` to require every complete Evaluator response to state its assigned run-local invocation number and reviewed commit or exact diff, and to request clarification when the number is unavailable. Committed as `1c6df28` (`Require invocation identity in Evaluator responses`).

## What was verified

`make -o install format-markdown FILES="harness/roles/evaluator.md"` passed with Prettier reporting no changes; `git diff --check` passed; `java harness/gates/handoff-complete.java harness/runs/Agent-T19-20261109-2124/implementor-handoff.md` passed. Manual review covered two successive invocations reviewing different changes, missing invocation identity, and preservation of independent evaluation, failure handling, and verbatim-retention requirements. No durable tests or scripts were added, as prohibited by the ticket. The review record is [evidence/implementation-review.md](evidence/implementation-review.md).

## What's uncertain

No unresolved implementation questions or human-only checks remain. The pre-existing in-progress edit to `harness/plan.md` was left untouched and excluded from the implementation commit; current run records and evidence also remain uncommitted.
