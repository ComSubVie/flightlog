# Agent-T55. Define awaiting-human and stopped states for audit runs

Draft from Compliance-03-20261202-0004: needs Ticket Author refinement before implementation

## Intent

The Orchestrator says paused and stopped audits follow the ticket-run rules, but those rules depend on a ticket status row and a ticket-specific human-acceptance record, and audits have neither. The Orchestrator's opening description also covers only tickets.

Source: Compliance-03-20261202-0004, report `## Findings` entry 11, at revision `89d836249387f4dca687aadc488cb03d7ca20834` (pass-4 corrections: one quotation's wording at `976b3755650becfe40199a982cf5b9d41ea8440b`, then the body's line-numbered `harness/roles/implementor.md` citation added to this line; pass-2 correction at `72601c2f939a08c1ccee8f833e89f9cc83dd0361` and first drafted at `a13ee79a4eaa490dd984dd29d8e190562cf067e3`, where the same lines hold the same text): `harness/roles/orchestrator.md:220` states "do not move a ticket or change a plan-row status" for audits and "Awaiting-human and stopped work otherwise follow the ticket-run rules."; `harness/roles/orchestrator.md:208` states "Do not set the check row to `in-progress`"; `harness/plan.md:5-9` defines `in-progress` and `awaiting-human` only as ticket statuses; `harness/templates/human-acceptance.md:7` requires "Canonical ticket ID" and `harness/templates/human-acceptance.md:57` offers "close the ticket as failed"; `harness/roles/orchestrator.md:1` states "You run one ticket from start to finish"; `harness/roles/implementor.md:35` allows a plan edit only when "the authoritative ticket's scope explicitly names an existing plan table/group and row by ticket ID, identifies every exact editable content column/cell (excluding `Status` and `Done on`), and states the intended content change".

## Scope and contract

- Decision needed before implementation; this draft does not prescribe an answer. The Ticket Author records the owner's decision before the ticket is dispatched. Competing states: audit runs have no status row, yet are told to follow ticket-run pause and stop rules that record status and use ticket-only templates. The owner must decide how a paused or stopped audit is recorded, resumed, and handed to a human, and which template applies.
- After the decision, the Orchestrator contract and any template the decision uses describe one audit pause/stop procedure with no ticket-only field or status left unresolved, and the Orchestrator's role summary does not contradict the decided audit procedure.
- This draft authorizes no `harness/plan.md` edit. Audit-status text is not a plan row cell, and `harness/roles/implementor.md:35` permits only exact named row/cell content edits. If the decision needs plan text, refinement must cite an existing exact authorization or name the authorized owner; otherwise that change stays outside this ticket.
- Preserve ticket-run behavior. Affected roles: Orchestrator, Auditor, Evaluator. Prerequisites: owner decision.
- Out of scope: the root `bugs-and-ideas.md` and the `docs/user-guide/` subtree; do not inspect or derive work from them.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T55.md`
- `harness/tickets/done/Agent-T55.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/roles/orchestrator.md`
- `harness/templates/human-acceptance.md` (only if the decision uses or changes it for audits)

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None: harness-documentation change with no executable behavior; state that explicitly. The Evaluator verifies the acceptance criteria by reading the exact changed lines.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Walk an audit pass through an awaiting-human pause and a stop using only the changed text and confirm every step names an existing record or template field.

## Acceptance criteria (the Evaluator judges)

- The recorded owner decision is implemented.
- Every audit pause and stop step refers to records and fields that exist for audits.
- Ticket-run pause and stop behavior is unchanged.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
