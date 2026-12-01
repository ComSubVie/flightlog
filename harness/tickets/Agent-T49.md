# Agent-T49. Route draft audit tickets through Ticket Author refinement before dispatch

Draft from Compliance-03-20261202-0004: needs Ticket Author refinement before implementation

## Intent

Auditors mark follow-up tickets as drafts that need Ticket Author refinement before implementation, and the Auditor contract says the Ticket Author removes the marker when refining. Neither the Ticket Author contract nor the Orchestrator contract mentions the marker. The Orchestrator is the only role that dispatches the Implementor, so nothing in the dispatch path stops a draft from being implemented unrefined.

Source: Compliance-03-20261202-0004, report `## Findings` entry 5, at revision `72601c2f939a08c1ccee8f833e89f9cc83dd0361` (pass-2 correction; first drafted at `a13ee79a4eaa490dd984dd29d8e190562cf067e3`, where the same lines hold the same text): `harness/roles/auditor.md:63` states "Mark the ticket `Draft from <run-id>: needs Ticket Author refinement before implementation` as the first line under the title; the Ticket Author removes that line when refining."; `harness/roles/ticket-author.md` and `harness/roles/orchestrator.md` contain no instruction about that marker (`grep -n 'Draft' harness/roles/orchestrator.md harness/roles/ticket-author.md` returns nothing); `.github/agents/orchestrator.agent.md:6` is the only wrapper `agents:` list and names `implementor`, and `harness/roles/orchestrator.md:1` says the change belongs to the Implementor; open tickets Bug-T11 to Bug-T15, Dev-T18, Dev-T19, and Agent-T45 to Agent-T57 currently carry the marker.

## Scope and contract

- Evidenced requirement (`harness/roles/auditor.md:63`): a ticket carrying the Auditor draft marker is not implemented before Ticket Author refinement, and the Ticket Author removes the marker when refining.
- The Orchestrator contract must not dispatch the Implementor for a ticket whose first line under the title is a `Draft from <run-id>:` marker. The Ticket Author contract must state that refining a draft removes the marker.
- Left to refinement and not prescribed by this draft: where the Orchestrator check happens (for example before or after run-folder creation), which outcome and status it records, and any further Ticket Author conditions for removing the marker or handling the `Source:` line.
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

- Read the changed Orchestrator text and confirm it names the exact marker and prevents Implementor dispatch, with the timing and outcome fixed during refinement. Read the Ticket Author text and confirm it covers marker removal on refinement.

## Acceptance criteria (the Evaluator judges)

- The Orchestrator contract prevents Implementor dispatch for a ticket carrying the draft marker, at the point and with the recorded outcome fixed during refinement.
- The Ticket Author contract states that refining a draft removes the marker.
- Auditor marker wording and existing tickets are unchanged.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
