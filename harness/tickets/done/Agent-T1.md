# Agent-T1. Align agent wrappers with their role contracts

## Intent

Several agent wrappers duplicate their full role workflow instead of identifying the matching role contract as the source of truth. This has allowed wrapper instructions to drift from the authoritative contracts, including the Orchestrator's commit-scope gate procedure.

## Scope and contract

- Update `.github/agents/evaluator.agent.md`, `.github/agents/implementor.agent.md`, and `.github/agents/orchestrator.agent.md` to identify the agent and point to the matching complete role contract under `harness/roles/`; do not restate or override role workflow in these wrappers.
- Extend only the exact declarable paths needed for those three wrappers in `harness/gates/commit-scope.java`. Keep all declarations exact-path-only; do not add a directory prefix or otherwise broaden existing path rules.
- Do not change any role contract, ticket, check definition, or gate behavior outside allowing the three exact wrapper paths when declared in the ticket.
- Prerequisites: None.

### Scope-gate allowances

- `.github/agents/evaluator.agent.md`
- `.github/agents/implementor.agent.md`
- `.github/agents/orchestrator.agent.md`

The same implementation commit must add these exact paths to the gate's declarable-path set.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None; there is no existing automated agent-wrapper consistency test.

Standard project checks:

- Documentation-only and harness-only changes: no project build/test checks are required.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before commit, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact changed Markdown paths>"` from the repository root, followed by `git diff --check`.
- Run `java harness/gates/commit-scope.java` with temporary path lists: verify that each exact wrapper path passes when declared, that an undeclared wrapper path fails, and that an unsupported allowance still fails.

## One-time manual verification

- Verify each changed wrapper's frontmatter name matches the role filename it points to, the role file exists, and the wrapper no longer contains duplicated workflow instructions.

## Acceptance criteria (the Evaluator judges)

- Each of the three named agent wrappers points to its correctly named complete role contract and does not restate or override that contract.
- `commit-scope.java` accepts only the three exact wrapper paths when individually declared, while continuing to reject undeclared wrapper paths, unsupported allowances, and unrelated paths.
- Existing role workflows and all other built-in and declared scope behavior remain unchanged.

## Optional: Specification changes

None.
