# Agent-T49. Route draft audit tickets through Ticket Author refinement before dispatch

Draft from Compliance-03-20261202-0004: needs Ticket Author refinement before implementation

## Intent

Auditors mark follow-up tickets as drafts that need Ticket Author refinement before implementation, but no other role acts on that marker. The Ticket Author contract does not mention it, and the Orchestrator does not check for it before dispatch, so a draft could be implemented unrefined.

Source: Compliance-03-20261202-0004, report `## Findings` entry 5, at revision `a13ee79a4eaa490dd984dd29d8e190562cf067e3`: `harness/roles/auditor.md:63` states "Mark the ticket `Draft from <run-id>: needs Ticket Author refinement before implementation` as the first line under the title; the Ticket Author removes that line when refining."; `harness/roles/ticket-author.md` and `harness/roles/orchestrator.md` contain no instruction about that marker (`grep -n 'Draft' harness/roles/orchestrator.md harness/roles/ticket-author.md` returns nothing); open tickets Bug-T11 to Bug-T15, Dev-T18, and Dev-T19 currently carry the marker.

## Scope and contract

- The Orchestrator's dispatch readiness checks must stop before creating an implementation run for a ticket whose first line under the title is a `Draft from <run-id>:` marker, and report that Ticket Author refinement is required.
- The Ticket Author contract must state that refining a draft removes the marker only after the ticket meets the template, and must preserve the `Source:` line.
- Do not change the Auditor's marker text or existing draft tickets. Affected roles: Orchestrator, Ticket Author. Prerequisites: None.
- Out of scope: the root `bugs-and-ideas.md` and the `docs/user-guide/` subtree; do not inspect or derive work from them.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T49.md`
- `harness/tickets/done/Agent-T49.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/roles/orchestrator.md`
- `harness/roles/ticket-author.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None: harness-documentation change with no executable behavior; state that explicitly. The Evaluator verifies the acceptance criteria by reading the exact changed lines.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Read the changed Orchestrator readiness text and confirm it names the exact marker and the stop outcome; read the Ticket Author text and confirm marker removal and `Source:` preservation.

## Acceptance criteria (the Evaluator judges)

- The Orchestrator contract stops before implementation dispatch for a ticket carrying the draft marker.
- The Ticket Author contract defines when and how the marker is removed and preserves the `Source:` line.
- Auditor marker wording and existing tickets are unchanged.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
