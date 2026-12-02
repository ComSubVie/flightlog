# Agent-T49. Route draft audit tickets through Ticket Author refinement before dispatch

## Intent

Auditors mark follow-up tickets as drafts that need Ticket Author refinement before implementation, and the Auditor contract says the Ticket Author removes the marker when refining. Neither the Ticket Author contract nor the Orchestrator contract mentions the marker. The Orchestrator is the only role that dispatches the Implementor, so nothing in the dispatch path stops a draft from being implemented unrefined.

Source: Compliance-03-20261202-0004, report `## Findings` entry 5, at revision `72601c2f939a08c1ccee8f833e89f9cc83dd0361` (pass-2 correction; first drafted at `a13ee79a4eaa490dd984dd29d8e190562cf067e3`, where the same lines hold the same text): `harness/roles/auditor.md:63` states "Mark the ticket `Draft from <run-id>: needs Ticket Author refinement before implementation` as the first line under the title; the Ticket Author removes that line when refining."; `harness/roles/ticket-author.md` and `harness/roles/orchestrator.md` contain no instruction about that marker (`grep -n 'Draft' harness/roles/orchestrator.md harness/roles/ticket-author.md` returns nothing); `.github/agents/orchestrator.agent.md:6` is the only wrapper `agents:` list and names `implementor`, and `harness/roles/orchestrator.md:1` says the change belongs to the Implementor; open tickets Bug-T11 to Bug-T15, Dev-T18, Dev-T19, and Agent-T45 to Agent-T57 currently carry the marker.

## Scope and contract

- Evidenced requirement (`harness/roles/auditor.md:63`): a ticket carrying the Auditor draft marker is not implemented before Ticket Author refinement, and the Ticket Author removes the marker when refining.
- After successful initial preflight and resolution of an open ticket's authoritative specification, the Orchestrator checks its first nonblank line after the title for the Auditor marker, `Draft from <run-id>: needs Ticket Author refinement before implementation`. If present, stop before branch creation, run-folder creation, ledger changes, or role dispatch. Return `Outcome: stopped`, `Ledger: unchanged`, `Run folder: none`, and `Ticket branch: none`; report that Ticket Author refinement is required. Do not automatically dispatch the Ticket Author or modify the ticket.
- Before every Implementor dispatch in a continuation, check the resolved ticket for the same marker. If present, do not dispatch; stop the active run under the Orchestrator's existing stopped-run procedure, preserving the ticket and ledger state.
- The Ticket Author removes the exact marker only after completing all applicable ticket-template and refinement requirements, resolving material policy questions, and confirming the ticket is ready for implementation. If a material question remains, keep the marker and ask the owner instead of treating partial edits as completed refinement.
- When removing the marker, preserve the ticket's `Source:` line and its historical run ID, report entry, quoted evidence, and revision citation. This refinement removes only Agent-T49's marker; do not change the Auditor's marker wording or any other existing draft ticket.
- Do not change the Auditor contract, role wrappers, or other dispatch permissions. Affected roles: Orchestrator and Ticket Author. Prerequisites: None.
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

## Mechanical checks

Durable automated tests:

- None: role-contract text has no executable test harness in the repository. The Evaluator verifies the manual contract scenarios below.

Standard project checks (retain only those that apply):

- No project build or test checks are required; this is a harness-documentation change with no executable behavior.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Evaluator manual scenario `draft-marker-blocks-initial-dispatch`: using a synthetic indexed open-ticket example whose first nonblank line after the title is the exact Auditor marker, trace preflight and ticket resolution through the Orchestrator contract. Confirm the stop occurs before branch/run-folder creation, ledger mutation, or role dispatch and reports the specified unchanged state. Compare an otherwise identical unmarked ticket and confirm it continues through the existing readiness and dispatch flow.
- Evaluator manual scenario `draft-marker-blocks-continuation`: using a synthetic active-run example with the marker present before an Implementor dispatch, confirm the Orchestrator stops under the existing active-run procedure without dispatching or changing ticket/ledger state.
- Evaluator manual scenario `ticket-author-removes-marker-only-after-refinement`: confirm a fully refined draft loses only the marker and retains its exact `Source:` citation; if a material owner decision remains unresolved, confirm the marker stays and the Ticket Author asks the owner.
- Confirm this refinement removes Agent-T49's marker but leaves the Auditor marker wording and every other existing draft ticket unchanged.

## Acceptance criteria (the Evaluator judges)

- The Orchestrator blocks a marked open ticket before creating a branch, run folder, ledger update, or role dispatch, with the specified stopped outcome; an unmarked control follows the existing path.
- A marked ticket encountered before a continuation Implementor dispatch is stopped without dispatch or ticket/ledger changes.
- The Ticket Author removes the marker only after complete refinement, retains the `Source:` evidence, and leaves unresolved drafts marked.
- This ticket's marker is removed by refinement; the Auditor marker wording and all other existing draft tickets remain unchanged.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
