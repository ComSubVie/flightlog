# Agent-T22. Check ticket verification against Evaluator requirements

## Intent

Agent-T10's ticket specified direct contract review, but its Evaluator interpreted the existing behavioral-test rule as requiring automated proof and paused for a test-path decision. Catch this mismatch during ticket authoring without changing the Evaluator's policy or weakening verification.

## Scope and contract

- Source: `harness/lessons/lesson-Agent-T10-20261109-2035.md`, Proposal 1. The prompting evidence is `harness/runs/Agent-T10-20261109-2035/evaluator-verdict-1.md` and `harness/runs/Agent-T10-20261109-2035/human-acceptance.md`.
- Update `harness/roles/ticket-author.md` to require checking each verification plan against the current Evaluator contract as well as the assigned role's documented capabilities before finalizing a ticket. Explicitly surface a conflicting or ambiguous test requirement for human clarification instead of silently waiving it or claiming a check passed.
- When a durable test is required and feasible, specify its exact repository path and any necessary exact scope-gate declarations. Preserve the existing Evaluator test rule, independent verdicts, meaningful acceptance checks, and existing capability and human-verification guidance. Do not edit the Evaluator contract, past tickets, run evidence, application behavior, or agent permissions.
- Add `harness/gates/ticket-verification-contract-test.py` as a standard-library regression test for the written Ticket Author guidance. Declare that exact path in `harness/gates/commit-scope.java` and verify declared, undeclared, and neighboring paths without broadening any prefix. Static text tests do not prove an agent follows the guidance at runtime.
- Prerequisites or dependencies: None.

### Scope-gate allowances

- `harness/roles/ticket-author.md`
- `harness/gates/ticket-verification-contract-test.py`
- `harness/gates/commit-scope.java`
- `harness/plan.md`
- `harness/tickets/Agent-T22.md`
- `harness/tickets/done/Agent-T22.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Run `python3 harness/gates/ticket-verification-contract-test.py`. Assert the written guidance requires comparing verification plans against both the Evaluator contract and assigned-role capabilities before finalization, surfacing ambiguity or conflicts for human clarification, and specifying exact paths and scope declarations when a durable test is required and feasible.
- Run `java harness/gates/commit-scope.java --self-test`. The exact test path must be accepted when declared and rejected when undeclared; a neighboring path must remain rejected. No prefix allowance may be added.
- Review an Agent-T10-style ticket with direct review and an ambiguous behavioral-test requirement: the guidance must surface the conflict rather than silently waive the test. Review an executable change with runnable behavior-facing tests: the tests remain required. Review a ticket with no new test deliverable: it must not invent one merely to satisfy path guidance.
- Confirm independent evaluation, existing role permissions, historical evidence, and application behavior are unchanged. Static checks do not prove runtime agent compliance.

Standard project checks:

- Harness-only role and gate changes: no application builds, tests, Checkstyle, or API generation are required.
- Inspect changed Markdown structure. Before a commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the changed-file list, and run `git diff --check`.

## One-time manual verification

- Implementor-performed: walk through the Agent-T10-style conflict and executable-change cases using the final guidance. No human-only verification is required unless the guidance itself exposes an unresolved policy conflict.

## Acceptance criteria (the Evaluator judges)

- Ticket Author guidance checks proposed verification against the Evaluator contract and assigned-role capabilities before finalization and surfaces unresolved conflicts for human clarification.
- Required feasible durable tests have exact repository paths and necessary exact declarations; existing checks and Evaluator requirements are not waived.
- The regression test and exact-path scope self-tests pass. Static checks are not represented as proof of actual agent runtime compliance.
- No historical run, completed ticket, application behavior, or unrelated permission is changed.

## Optional: Specification changes

None.
