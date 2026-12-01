# Agent-T48. Re-baseline Agent-T1 against the current plan columns

Draft from Compliance-03-20261202-0004: needs Ticket Author refinement before implementation

## Intent

Open ticket Agent-T1 requires writing a per-ticket Token cost cell in `harness/plan.md`, but the plan's ticket tables have no Token cost column. The column was removed on the same day the ticket was written, so its acceptance criteria cannot be met as stated.

Source: Compliance-03-20261202-0004, report `## Findings` entry 4, at revision `72601c2f939a08c1ccee8f833e89f9cc83dd0361` (pass-2 correction; first drafted at `a13ee79a4eaa490dd984dd29d8e190562cf067e3`, where the same lines hold the same text): `harness/tickets/Agent-T1.md:5` states "Finished tickets can retain `not recorded` in the plan's Token cost column"; `harness/tickets/Agent-T1.md:39` states "the explicit finalization command may update only that exact ticket's Token cost cell in `harness/plan.md`"; `harness/tickets/Agent-T1.md:88` repeats the cell requirement; `harness/plan.md:23` and `harness/plan.md:100` define the columns as `| Ticket | Status | Specification | Done on |`; `git log -S'Token cost' -- harness/plan.md` shows the column last changed in commit `1618ee7` (2026-11-15).

## Scope and contract

- Decision needed before implementation; this draft does not prescribe an answer. The Ticket Author records the owner's decision before the ticket is dispatched. Competing states: Agent-T1's requirements target a plan column that the plan no longer has. Options include restoring a token column in the plan, recording token totals elsewhere (for example the run log `## Metrics` footer), or withdrawing Agent-T1.
- If the decision keeps Agent-T1, every acceptance criterion and named test in `harness/tickets/Agent-T1.md` refers only to ledger structures that exist or that the ticket itself is explicitly authorized to add.
- If the decision withdraws Agent-T1, refinement names the authorized owner and the exact lifecycle operation, and records where it is authorized. This draft authorizes no plan status, `Done on`, or ticket-location change.
- Affected roles: Ticket Author (refinement) and Orchestrator (metrics). Prerequisites: owner decision; Agent-T47 determines Agent-T1's identifier.
- Out of scope: the root `bugs-and-ideas.md` and the `docs/user-guide/` subtree; do not inspect or derive work from them.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T48.md`
- `harness/tickets/done/Agent-T48.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/tickets/Agent-T1.md` (only if the decision keeps Agent-T1 and changes its requirements)

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None: harness-documentation change with no executable behavior; state that explicitly. The Evaluator verifies the acceptance criteria by reading the exact changed lines.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- If Agent-T1 is kept, compare every plan-column reference in the resulting Agent-T1 specification against the column headers in `harness/plan.md`. If it is withdrawn, confirm the recorded owner and operation were applied by that owner.

## Acceptance criteria (the Evaluator judges)

- The recorded owner decision is implemented.
- If Agent-T1 is kept, it names no nonexistent plan column, and its tests and acceptance criteria are satisfiable against the current or explicitly authorized ledger.
- If Agent-T1 is withdrawn, the withdrawal is carried out only by the named authorized owner, and this ticket's implementation makes no lifecycle change of its own.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
