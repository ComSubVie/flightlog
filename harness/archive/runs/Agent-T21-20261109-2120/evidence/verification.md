# Agent-T21 verification evidence

## Automated checks

- `python3 harness/gates/ticket-verification-contract-test.py` — PASS: all four static guidance checks passed; output explicitly says this does not prove agent runtime compliance.
- `java harness/gates/commit-scope.java --self-test` — PASS: 138 scope fixtures and 17 static Ticket Author wrapper fixtures passed.
- Focused scope fixtures — PASS: declared `harness/gates/ticket-verification-contract-test.py` accepted; the undeclared path, neighboring path with only the exact allowance, and neighboring path declared as an allowance were all rejected.
- `make -o install format-markdown FILES="harness/roles/ticket-author.md"` — PASS: Prettier reported the file unchanged.
- `git diff --check` — PASS: no whitespace errors.

## Manual scenario review

- Agent-T10-style plan: compared the direct-review plan and missing authorized test path against the Evaluator contract and Implementor capabilities as directed by the final Ticket Author text. The text requires surfacing the test requirement and mismatch for human clarification instead of silently waiving it or claiming completion; it also requires exact test paths and declarations when a durable test is required and feasible.
- Executable behavior change with runnable behavior-facing tests: the preserved instruction explicitly forbids using the unavailable-dispatch guidance to waive those tests when the assigned role can run them.
- Ticket with no required new test deliverable: the new path rule expressly says it does not require inventing a test deliverable.
- These are direct static source/contract reviews, not Ticket Author runtime sessions. No actual agent runtime compliance was exercised or established.

## Scope and unchanged policy review

- Reviewed implementation diff is limited to `harness/roles/ticket-author.md`, `harness/gates/ticket-verification-contract-test.py`, and `harness/gates/commit-scope.java`; `harness/plan.md` is Orchestrator-owned and excluded from the implementation commit.
- The Evaluator contract, past tickets, run evidence, application behavior, and unrelated agent permissions are unchanged.
