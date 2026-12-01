# Agent-T53. Decide which harness files Agent tickets may declare

Draft from Compliance-03-20261202-0004: needs Ticket Author refinement before implementation

## Intent

Several harness files that role contracts or findings may need to change cannot be declared in a ticket's scope-gate allowances, while sibling files can. An Agent ticket that must change one of them cannot pass the implementation gate without a gate change.

Source: Compliance-03-20261202-0004, report `## Findings` entry 9, at revision `a13ee79a4eaa490dd984dd29d8e190562cf067e3`: `harness/gates/commit-scope.java:27-30` makes only the evaluator, implementor, orchestrator, and ticket-author wrappers declarable; probes declaring `.github/agents/auditor.agent.md`, `harness/templates/lesson.md`, and `CLAUDE.md` each exit 1 with "FAIL: unsupported ticket-declared allowance"; `harness/commit-messages.md` is also neither built-in nor declarable in `harness/gates/commit-scope.java:12-78`, while all seven `harness/roles/*.md` files, `harness/templates/ticket.md`, and `harness/templates/human-acceptance.md` are declarable.

## Scope and contract

- Decision needed before implementation; this draft does not prescribe an answer. The Ticket Author records the owner's decision before the ticket is dispatched. Competing states: role contracts reference the auditor, learner, and archiver wrappers, `harness/templates/lesson.md`, `harness/commit-messages.md`, and `CLAUDE.md` as harness sources, but the gate permits declaring only some peer files. The owner must decide which of these exact paths become declarable.
- After the decision, each chosen path is accepted only as an exact declared allowance and still rejected when undeclared; unchosen paths keep being rejected.
- Do not add directory allowances. Prerequisites: owner decision. Dependent tickets: Agent-T46, Agent-T50, Agent-T56.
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

- `java harness/gates/commit-scope.java --self-test` includes, for each newly declarable path, one fixture where the declared path exits 0 and one where the undeclared path exits 1.

Standard project checks (retain only those that apply):

- Gate changes: run `java harness/gates/commit-scope.java --self-test`, `java harness/gates/handoff-complete.java --self-test`, and `java harness/gates/preflight.java --self-test`; each must exit 0.
- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Run the gate against temporary declared and undeclared path lists for each chosen path and record the exit codes.

## Acceptance criteria (the Evaluator judges)

- The recorded owner decision is implemented exactly.
- Each newly declarable path passes only when declared.
- No other gate behavior changes.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
