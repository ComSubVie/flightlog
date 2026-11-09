# Agent-T19. Identify the invocation in every Evaluator response

## Intent

Evaluator responses need to identify the invocation they belong to, not just the reviewed change. Without that identity, a run can retain numbered verdict files while the responses themselves do not meet the Orchestrator's evidence contract.

## Scope and contract

- Source: `harness/lessons/lesson-Agent-T18-20261109-1631.md`, Proposal 1. The prompting evidence is `harness/runs/Agent-T18-20261109-1631/run.log`, `harness/runs/Agent-T18-20261109-1631/evaluator-verdict-1.md`, and `harness/runs/Agent-T18-20261109-1631/evaluator-verdict-2.md`.
- Update `harness/roles/evaluator.md` to require every complete Evaluator response to state its assigned run-local invocation number and the reviewed commit or exact diff. If the invocation identity is unavailable, ask for clarification instead of guessing or claiming a complete response.
- Preserve the existing independent verdict, check reporting, failure handling, and verbatim-retention requirements. Do not edit historical records, fabricate missing invocation identities, or change application behavior or agent permissions.
- Prerequisites or dependencies: None.

### Scope-gate allowances

- `harness/roles/evaluator.md`
- `harness/plan.md`
- `harness/tickets/Agent-T19.md`
- `harness/tickets/done/Agent-T19.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None. This is a role-contract-only change; do not add scripts or test tooling.
- Review the revised contract against two successive invocations reviewing different changes: each response must state the assigned invocation number and reviewed commit or exact diff, while keeping the full verdict and checks.
- Review the missing-identity case: the Evaluator must request clarification rather than invent a number or present the response as complete.
- Confirm independent evaluation, verbatim retention, incomplete-response handling, and historical records remain unchanged.

Standard project checks:

- Harness-only role-contract changes: no application builds, tests, Checkstyle, or API generation are required.
- Inspect changed Markdown structure. Before a commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the changed-file list, and run `git diff --check`.

## One-time manual verification

- Evaluator-performed: inspect the final contract using the successive-invocation and missing-identity cases above; confirm it requires an explicit identity without modifying or reconstructing historical responses.

## Acceptance criteria (the Evaluator judges)

- Every complete Evaluator response is required to identify its assigned run-local invocation number and the reviewed commit or exact diff.
- Missing invocation identity triggers clarification, not a guessed number or complete-response claim.
- Existing independence, evidence-retention and failure rules, historical evidence, permissions, and application behavior remain unchanged.

## Optional: Specification changes

None.
