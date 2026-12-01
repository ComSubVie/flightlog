# Agent-T51. Decide the Auditor's role in audit learning capture

Draft from Compliance-03-20261202-0004: needs Ticket Author refinement before implementation

## Intent

The Orchestrator contract applies technical learning capture to every ticket and audit run. However, its declaration rule names only Implementor and Evaluator dispatches. The shared learnings document gives consumption to the Implementor, Evaluator, and Orchestrator, capture to the Implementor and Evaluator, and persistence to the Orchestrator. The Auditor contract does not mention learnings. No current rule establishes an Auditor obligation to load learnings or declare candidates, so it is unclear what an audit run's capture consists of. Whether to extend the obligation to the Auditor is an owner decision.

Source: Compliance-03-20261202-0004, report `## Findings` entry 7, at revision `72601c2f939a08c1ccee8f833e89f9cc83dd0361` (pass-2 correction; first drafted at `a13ee79a4eaa490dd984dd29d8e190562cf067e3`, where the same lines hold the same text): `harness/roles/orchestrator.md:21` states "Follow [technical learning capture](../../learnings/README.md) for every ticket and audit run" and "Include the shared document and required learning declarations in each Implementor/Evaluator dispatch"; `learnings/README.md:7` states "The Implementor, Evaluator, and Orchestrator read this document"; `learnings/README.md:11` assigns candidate capture to "The Implementor" and "The Evaluator"; `learnings/README.md:17` states "The Orchestrator owns persistence"; `learnings/README.md:21` states "For an audit, use a separate learning-only commit"; `grep -n -i learning harness/roles/auditor.md` returns nothing.

## Scope and contract

- Decision needed before implementation; this draft does not prescribe an answer. The Ticket Author records the owner's decision before the ticket is dispatched. Competing states: `harness/roles/orchestrator.md:21` applies learning capture to audit runs, while `learnings/README.md` assigns consumption, capture, and declarations only to other roles and the Auditor contract has no learning rule. Options include extending consumption and declarations to the Auditor (with matching Orchestrator dispatch and acceptance text), stating that an audit run's capture is limited to the Orchestrator's own discoveries, or another owner-chosen model.
- After the decision, the Orchestrator, Auditor, and `learnings/README.md` describe the same audit-run learning responsibilities. Persistence stays with the Orchestrator unless the decision explicitly says otherwise.
- Affected roles: Auditor, Orchestrator. Prerequisites: owner decision.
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

- Read the changed Auditor, Orchestrator, and learnings text and confirm that the audit-run consumption, declaration, and persistence responsibilities match the recorded decision.

## Acceptance criteria (the Evaluator judges)

- The recorded owner decision is implemented.
- The Orchestrator, Auditor, and `learnings/README.md` do not contradict each other on audit-run learning responsibilities.
- Persistence ownership matches the recorded decision.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
