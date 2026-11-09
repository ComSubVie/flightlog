# Agent-T19 implementation verification

## Durable regression

Command: `python3 harness/gates/evaluator-invocation-contract-test.py`.

Final result: exit 0; all three tests passed: written guidance and preserved evaluator requirements, distinct identities across successive invocations, and clarification without a fabricated identity or complete verdict when identity is missing. The successive-invocation test includes wrong-number, wrong-change, and missing-number negative controls. The missing-identity test includes guessed-number, claimed-verdict, and absent-clarification negative controls. The command printed: `LIMIT: static contract checks do not prove actual runtime agent compliance.`

An earlier test run exposed that the missing-identity validator did not detect a guessed number written in the explicit assigned-number label. The validator was tightened and a negative control for a guessed natural-language invocation number was added before the successful final run.

## Exact-path scope gate

Command: `java harness/gates/commit-scope.java --self-test`.

Final result: exit 0; 143 commit-scope fixtures and 17 existing Ticket Author wrapper fixtures passed. For the new exact path, the self-tests accepted it when declared, rejected it when undeclared, rejected a neighboring path when only the exact path was declared, and rejected declaration of that neighboring path.

Command: `java harness/gates/commit-scope.java harness/runs/Agent-T19-20261109-2129/changed-paths-1.txt harness/runs/Agent-T19-20261109-2129/ticket-allowances.txt`.

Result: exit 0, `OK: commit scope clean`. The changed-path manifest contains only `harness/gates/commit-scope.java`, `harness/gates/evaluator-invocation-contract-test.py`, and `harness/tickets/Agent-T19.md`; the amended ticket's allowances are retained in the matching run-root manifest.

## Markdown and review

Confirmed `frontend/node_modules/.bin/prettier` is executable. Ran `make -o install format-markdown FILES="harness/tickets/Agent-T19.md"` from the repository root; Prettier reported the ticket unchanged. `git diff --check` passed.

Manually reviewed the successive-invocation examples against Agent-T18 Proposal 1: each complete response example states its own invocation and distinct reviewed change while retaining verdict and checks. The missing-identity example requires clarification and does not invent an invocation or present a verdict. The static regression checks the written Evaluator guidance for complete-response identity, review identity, check reporting, preserved independent review, verbatim retention, and incomplete/failure handling.

The earlier Agent-T19 Evaluator verdict, its human-acceptance record, the Agent-T18 prompting records, and the already-committed Evaluator role guidance were not modified in this worktree. No application behavior, permissions, or application surfaces were changed. Runtime agent compliance is not established by this static test.
