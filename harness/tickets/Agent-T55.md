# Agent-T55. Define awaiting-human and stopped states for audit runs

## Intent

The Orchestrator delegates audit `awaiting-human` and stopped outcomes to ticket-run rules, although audits have no ticket status row and the human-acceptance template is ticket-specific. The owner has decided that audits must continue through evaluation and closeout when a policy ambiguity is found; the Auditor records and tickets the ambiguity instead of pausing for a human decision.

Source: Compliance-03-20261202-0004, report `## Findings` entry 11, at revision `89d836249387f4dca687aadc488cb03d7ca20834` (pass-4 corrections: one quotation's wording at `976b3755650becfe40199a982cf5b9d41ea8440b`, then the body's line-numbered `harness/roles/implementor.md` citation added to this line; pass-2 correction at `72601c2f939a08c1ccee8f833e89f9cc83dd0361` and first drafted at `a13ee79a4eaa490dd984dd29d8e190562cf067e3`, where the same lines hold the same text): `harness/roles/orchestrator.md:220` states "do not move a ticket or change a plan-row status" for audits and "Awaiting-human and stopped work otherwise follow the ticket-run rules."; `harness/roles/orchestrator.md:208` states "Do not set the check row to `in-progress`"; `harness/plan.md:5-9` defines `in-progress` and `awaiting-human` only as ticket statuses; `harness/templates/human-acceptance.md:7` requires "Canonical ticket ID" and `harness/templates/human-acceptance.md:57` offers "close the ticket as failed"; `harness/roles/orchestrator.md:1` states "You run one ticket from start to finish"; `harness/roles/implementor.md:35` allows a plan edit only when "the authoritative ticket's scope explicitly names an existing plan table/group and row by ticket ID, identifies every exact editable content column/cell (excluding `Status` and `Done on`), and states the intended content change".

## Scope and contract

- For an audit run, policy ambiguity is an audit finding, not a human-pause condition. The Auditor records the competing statements and source evidence as `decision needed`, opens or identifies the required follow-up ticket under the existing Auditor rules, and does not choose policy. The Orchestrator continues the audit through Evaluator review and closeout; the Evaluator checks that the ambiguity is accurately reported and ticketed rather than returning `awaiting-human` because the policy decision remains open.
- Audit run outcomes are `done`, `failed`, or `stopped`; `awaiting-human` and ticket-specific `human-acceptance.md` do not apply to audit runs. A preflight stop before a run folder exists leaves the Compliance ledger unchanged. A confirmed terminal execution or verification blocker that prevents the run from continuing under existing retry rules may end the run as `stopped`; record the actual blocker and preserve all artifacts. In every audit closeout or stop, do not move a ticket, change a plan-row status, or make an Orchestrator-owned Compliance ledger change. Report `Ledger: unchanged`, except for changes already committed by the Auditor.
- If the coordinator explicitly requests continuation after a stopped audit's cause is corrected, start a new linked audit run using the normal audit preflight, timestamp, baseline, run-folder, and dispatch procedure. Preserve the stopped run and its commits and artifacts; do not resume by appending to its log, reuse its run ID, or create a ticket branch or ticket status row.
- Preserve ticket-run behavior, including ticket `awaiting-human` and its human-acceptance procedure. Do not edit `harness/templates/human-acceptance.md` or `harness/plan.md`. Affected roles: Orchestrator and Evaluator. Prerequisites: None.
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
- `harness/roles/evaluator.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None: role-prompt behavior has no executable test harness. The Evaluator verifies the exact role-contract changes and performs each named walkthrough below; no application build or test checks apply.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Walk an audit with an unresolved policy choice from Auditor inspection through report, follow-up ticket, Evaluator review, and closeout. Confirm the Auditor records the competing evidence without choosing policy, the follow-up is opened or identified, and neither role pauses the audit as `awaiting-human` or creates a ticket-specific human-acceptance record. Confirm the audit outcome and Compliance ledger match the documented closeout rules.
- Walk a genuine post-folder operational blocker through `stopped` closeout. Confirm the run log and return block record `stopped` with `Ledger: unchanged`, no ticket status is changed, and the Orchestrator does not overwrite Auditor-owned ledger changes. Then walk an explicitly authorized continuation after correcting the blocker: confirm it creates a new linked run with a fresh timestamp and baseline while preserving the original stopped run and artifacts.
- Walk a ticket run with a human-only acceptance requirement through `awaiting-human` and its existing human-acceptance procedure. Confirm the ticket workflow remains unchanged and is not conflated with audit handling.
- Walk a preflight failure before audit run-folder creation. Confirm no role is dispatched, no Learner is dispatched, no run folder is created, and the Compliance ledger remains unchanged.

## Acceptance criteria (the Evaluator judges)

- An ambiguous audit policy finding is documented with its competing statements and evidence, ticketed under the Auditor's existing rules, and carried through Evaluator review and audit closeout without an `awaiting-human` outcome or a ticket-specific human-acceptance record.
- Audit outcomes and stops use only records that exist for audits: no ticket status or Orchestrator-owned Compliance ledger change is made; the run log and return block report the actual outcome and ledger state, preserving any Auditor-owned ledger changes.
- A stopped audit remains immutable. An explicitly authorized continuation after the cause is corrected uses a new linked audit run with a fresh timestamp and baseline, preserving the earlier run and artifacts.
- A preflight stop before folder creation creates no run folder, dispatches no role, and leaves the ledger unchanged.
- Ticket-run pause and stop behavior is unchanged.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
