# Agent-T19. Identify the invocation in every Evaluator response

## Intent

Evaluator responses need to identify the invocation they belong to, not just the reviewed change. Without that identity, a run can retain numbered verdict files while the responses themselves do not meet the Orchestrator's evidence contract.

## Scope and contract

- Source: `harness/lessons/lesson-Agent-T18-20261109-1631.md`, Proposal 1. The prompting evidence is `harness/runs/Agent-T18-20261109-1631/run.log`, `harness/runs/Agent-T18-20261109-1631/evaluator-verdict-1.md`, and `harness/runs/Agent-T18-20261109-1631/evaluator-verdict-2.md`.
- Update `harness/roles/evaluator.md` to require every complete Evaluator response to state its assigned run-local invocation number and the reviewed commit or exact diff. If the invocation identity is unavailable, ask for clarification instead of guessing or claiming a complete response.
- Add a durable standard-library regression test at `harness/gates/evaluator-invocation-contract-test.py` for the written Evaluator guidance and successive-invocation and missing-identity cases. Declare that exact path in `harness/gates/commit-scope.java` with self-tests for declared, undeclared, and neighboring paths without broadening a prefix. Static checks do not prove an agent follows the guidance at runtime.
- Preserve the existing independent verdict, check reporting, failure handling, and verbatim-retention requirements. Do not edit historical records, fabricate missing invocation identities, or change application behavior or agent permissions.
- Prerequisites or dependencies: None.

### Scope-gate allowances

- `harness/roles/evaluator.md`
- `harness/plan.md`
- `harness/tickets/Agent-T19.md`
- `harness/tickets/done/Agent-T19.md`
- `harness/gates/evaluator-invocation-contract-test.py`
- `harness/gates/commit-scope.java`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Run `python3 harness/gates/evaluator-invocation-contract-test.py`. Verify the written contract requires each complete response to identify the assigned run-local invocation number and reviewed commit or exact diff, and requires clarification rather than guessing or claiming completeness when identity is unavailable. Exercise successive-invocation and missing-identity cases, including negative controls; explicitly state that static checks do not establish agent compliance at runtime.
- Run `java harness/gates/commit-scope.java --self-test`. The exact new test path must be accepted when declared and rejected when undeclared; a neighboring path must remain rejected, with no prefix allowance.
- Review the revised contract against two successive invocations reviewing different changes: each response must state the assigned invocation number and reviewed commit or exact diff, while keeping the full verdict and checks.
- Review the missing-identity case: the Evaluator must request clarification rather than invent a number or present the response as complete.
- Confirm independent evaluation, verbatim retention, incomplete-response handling, and historical records remain unchanged.

Standard project checks:

- Harness-only role-contract and gate changes: no application builds, tests, Checkstyle, or API generation are required.
- Inspect changed Markdown structure. Before a commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the changed-file list, and run `git diff --check`.

## One-time manual verification

- Evaluator-performed: inspect the final contract using the successive-invocation and missing-identity cases above; confirm it requires an explicit identity without modifying or reconstructing historical responses.

## Acceptance criteria (the Evaluator judges)

- Every complete Evaluator response is required to identify its assigned run-local invocation number and the reviewed commit or exact diff.
- Missing invocation identity triggers clarification, not a guessed number or complete-response claim.
- The durable regression test and exact-path scope-gate self-tests pass; their limits regarding runtime agent compliance are explicit.
- Existing independence, evidence-retention and failure rules, historical evidence, permissions, and application behavior remain unchanged.

## Optional: Specification changes

None.
