# Agent-T19 continuation verification evidence

Run: `Agent-T19-20261109-2137`. The following records the checks run for the existing implementation commits `1c6df28a92edbb2408020792e2f365864c8b0f50` and `cf2167a344ee3074aba6639143cdd046eed4e96c`.

## Durable regression

Command: `python3 harness/gates/evaluator-invocation-contract-test.py`

Observed result: exit 0; all three tests passed: `test_written_guidance_and_preserved_evaluator_requirements`, `test_successive_invocations_identify_distinct_reviewed_changes`, and `test_missing_identity_requires_clarification_without_a_complete_verdict`. The program printed `LIMIT: static contract checks do not prove actual runtime agent compliance.`

## Exact-path scope gate

Command: `java harness/gates/commit-scope.java --self-test`

Observed result: exit 0. Focused fixture output:

```text
PASS: declared Evaluator invocation-contract test exact path (expected exit 0, got 0)
PASS: undeclared Evaluator invocation-contract test exact path (expected exit 1, got 1)
PASS: neighboring Evaluator invocation-contract test path not covered by declaration (expected exit 1, got 1)
PASS: neighboring Evaluator invocation-contract test path is not declarable (expected exit 1, got 1)
```

## Markdown and whitespace

Command: `frontend/node_modules/.bin/prettier --check harness/roles/evaluator.md harness/tickets/Agent-T19.md`

Observed result: exit 0; `All matched files use Prettier code style!`

Commands: `git diff --check` for the Markdown in each implementation commit, and for the combined implementation diff across `harness/roles/evaluator.md`, `harness/gates/commit-scope.java`, `harness/gates/evaluator-invocation-contract-test.py`, and `harness/tickets/Agent-T19.md`.

Observed result: all commands exited 0 with no whitespace errors. The combined-diff check left the existing working-tree changes untouched.

## Commit presence

Command: `git merge-base --is-ancestor 1c6df28a92edbb2408020792e2f365864c8b0f50 HEAD` and the same ancestry check for `cf2167a344ee3074aba6639143cdd046eed4e96c`.

Observed result: both commands exited 0; `both_implementation_commits_in_HEAD_history=PASS`.
