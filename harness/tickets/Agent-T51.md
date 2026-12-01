# Agent-T51. Require Auditor learning consumption and declarations

Draft from Compliance-03-20261202-0004: needs Ticket Author refinement before implementation

## Intent

The Orchestrator applies technical learning capture to every audit run, but the shared learnings document and the Auditor contract do not tell the Auditor to load learnings or declare candidates. The audit's worker therefore has no instruction to produce what the Orchestrator must reconcile.

Source: Compliance-03-20261202-0004, report `## Findings` entry 7, at revision `a13ee79a4eaa490dd984dd29d8e190562cf067e3`: `harness/roles/orchestrator.md:21` states "Follow [technical learning capture](../../learnings/README.md) for every ticket and audit run" and "Include the shared document and required learning declarations in each Implementor/Evaluator dispatch"; `learnings/README.md:7` states "The Implementor, Evaluator, and Orchestrator read this document"; `learnings/README.md:21` states "For an audit, use a separate learning-only commit"; `grep -n -i learning harness/roles/auditor.md` returns nothing.

## Scope and contract

- The Auditor contract and `learnings/README.md` must state that the Auditor consumes relevant topics and returns `LEARNINGS LOADED:` plus `LEARNINGS: candidates` or `LEARNINGS: none - <specific reason>` in its existing report or handoff.
- The Orchestrator's dispatch rule must include the shared document and the declaration requirement in Auditor dispatches.
- Do not give the Auditor permission to write `learnings/` files; persistence stays with the Orchestrator. Affected roles: Auditor, Orchestrator. Prerequisites: None.
- Out of scope: the root `bugs-and-ideas.md` and the `docs/user-guide/` subtree; do not inspect or derive work from them.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T51.md`
- `harness/tickets/done/Agent-T51.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/roles/auditor.md`
- `harness/roles/orchestrator.md`
- `learnings/README.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None: harness-documentation change with no executable behavior; state that explicitly. The Evaluator verifies the acceptance criteria by reading the exact changed lines.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Read the changed Auditor, Orchestrator, and learnings text and confirm consumption, declaration, and Orchestrator-only persistence are consistent.

## Acceptance criteria (the Evaluator judges)

- The Auditor contract requires learning consumption and a learning declaration in its existing artifact.
- The Orchestrator includes the requirement in Auditor dispatch.
- Only the Orchestrator persists learning topics.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
