# Agent-T53. Decide which harness files Agent tickets may declare

Draft from Compliance-03-20261202-0004; owner decision incorporated.

## Intent

Several harness files that role contracts or findings may need to change cannot be declared in a ticket's scope-gate allowances, while sibling files can. Agent-T50 and Agent-T56 identify exact files they may need to change, and Dev-T14 independently requires a bounded set of exact declaration additions. The gate needs a consistent, exact-path policy for these shared harness sources.

Source: Compliance-03-20261202-0004, report `## Findings` entry 9, at revision `a13ee79a4eaa490dd984dd29d8e190562cf067e3`: `harness/gates/commit-scope.java:27-30` makes only the evaluator, implementor, orchestrator, and ticket-author wrappers declarable; probes declaring `.github/agents/auditor.agent.md`, `harness/templates/lesson.md`, and `CLAUDE.md` each exit 1 with "FAIL: unsupported ticket-declared allowance"; `harness/commit-messages.md` is also neither built-in nor declarable in `harness/gates/commit-scope.java:12-78`, while all seven `harness/roles/*.md` files, `harness/templates/ticket.md`, and `harness/templates/human-acceptance.md` are declarable.

## Scope and contract

- Owner decision: make exactly these six paths declarable: `.github/agents/auditor.agent.md`, `.github/agents/learner.agent.md`, `.github/agents/archiver.agent.md`, `harness/templates/lesson.md`, `harness/commit-messages.md`, and `CLAUDE.md`. This set is already authorized by the exact-path extension in [Dev-T14](../Dev-T14.md); `harness/templates/lesson.md` is also an explicit prerequisite for [Agent-T50](./Agent-T50.md), and `.github/agents/auditor.agent.md` is a possible implementation path in [Agent-T56](../Agent-T56.md).
- Add each chosen path as an exact declarable entry. A changed path is accepted only when its exact path is declared in the ticket allowance file; it remains rejected when undeclared. Do not add a prefix, wildcard, or directory allowance, and do not add any other path under this ticket.
- Preserve all existing declarable and built-in behavior. Prerequisites: owner decision recorded above. Dependent tickets: Agent-T46, Agent-T50, Agent-T56, and Dev-T14. These tickets must follow Agent-T53 when changing `harness/gates/commit-scope.java`; Dev-T14 must consume and preserve these exact entries and its own separate exact-path additions without duplicating or weakening the policy.
- Out of scope: the root `bugs-and-ideas.md` and the `docs/user-guide/` subtree; do not inspect or derive work from them.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T53.md`
- `harness/tickets/done/Agent-T53.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- None. `harness/gates/commit-scope.java` is a built-in commit-scope path.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- `java harness/gates/commit-scope.java --self-test` includes, for each of the six newly declarable paths, a fixture where that exact declared path exits 0, a fixture where the same changed path is undeclared and exits 1, and a fixture where a neighboring changed path is paired with the exact declaration and exits 1. Use `.github/agents/auditor-extra.agent.md`, `.github/agents/learner-extra.agent.md`, `.github/agents/archiver-extra.agent.md`, `harness/templates/lesson-extra.md`, `harness/commit-messages-extra.md`, and `CLAUDE-extra.md` as the respective neighboring paths. It also rejects `.github/agents/`, `harness/templates/`, and `harness/` as directory allowances. Existing fixtures for all unchanged gate behavior continue to pass.

Standard project checks (retain only those that apply):

- Gate changes: run `java harness/gates/commit-scope.java --self-test`, `java harness/gates/handoff-complete.java --self-test`, and `java harness/gates/preflight.java --self-test`; each must exit 0.
- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Run the gate against temporary path lists for each of the six exact paths, both declared and undeclared, and record the exit codes. Confirm a neighboring path and a directory allowance are rejected, and confirm the existing exact `harness/templates/ticket.md` rule still works.

## Acceptance criteria (the Evaluator judges)

- Exactly the six owner-approved paths are newly declarable; each passes only when declared. Neighboring paths and directory allowances remain rejected.
- The Agent-T50 and Agent-T56 paths they rely on are supported without weakening the gate, and Dev-T14 can consume these additions while adding only its own exact paths.
- No other gate behavior changes; all applicable gate self-tests pass.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
