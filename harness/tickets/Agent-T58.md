# Agent-T58. Decide the ticket types of Dev-T11 and Dev-T13

## Intent

The plan classifies one-off tickets by primary deliverable, but two completed `Dev-` tickets have deliverables that match other type definitions. The owner has confirmed that they keep their existing IDs and types as historical classifications. The owner has also confirmed that `Feature-T24`, whose earlier draft was renamed to `Dev-T13`, is available for future allocation because no current ticket exists under that ID.

Source: Compliance-03-20261202-0004, report `## Findings` entry 15, at revision `eb061fd01036f5c9c7d1d2c2a3f772f768b13bb7` (pass-3 correction; first drafted at `72601c2f939a08c1ccee8f833e89f9cc83dd0361`): `harness/plan.md:17` states "`Agent-T<n>` for agent workflow/harness changes, `Feature-T<n>` for new application functionality", "`Dev-T<n>` for development infrastructure/tooling", "Classify by primary deliverable", and "never reuse an ID or overwrite a destination"; `harness/roles/implementor.md:1` states "tooling remain `Dev-` when they do not primarily change the agent harness"; `harness/plan.md:55` lists Dev-T11 "Fix exact Orchestrator learning closeout allowances" and `harness/tickets/done/Dev-T11.md:5` states "The commit-scope gate already accepts a valid flat `learnings/orchestrator/*.md` path as a built-in changed path, but rejects that same path when it appears as an exact ticket-declared allowance"; `harness/plan.md:103` lists Agent-T44 "Allow verified active-run ledger edits at revision preflight", whose `harness/tickets/done/Agent-T44.md:13` assigns a scope-gate extension to `harness/gates/commit-scope.java`; `harness/plan.md:57` lists Dev-T13 "Record optional battery metadata and unknown lifetime cycles", and `harness/tickets/done/Dev-T13.md:5` states "Let battery managers record available battery metadata"; commit `0efe9dd` ("Add Feature-T24 ticket", 2026-11-30) added the specification as Feature-T24, and commit `dae02b7` ("Correct Dev-T13 ticket ID and charge-count requirements", 2026-11-30) renamed `harness/tickets/Feature-T24.md` to `harness/tickets/Dev-T13.md` and replaced the Feature-T24 plan row with a Dev-T13 row; no current plan row or specification uses `Feature-T24`.

## Scope and contract

- Preserve `Dev-T11` and `Dev-T13` as completed tickets under their existing IDs, `Dev-` plan group, specification paths, and historical classifications. Do not rename, move, reclassify, or rewrite either ticket or its plan row. Record these as owner-approved historical exceptions to prospective primary-deliverable classification.
- Record the separate owner-approved exception that `Feature-T24` is available for future allocation because no current ticket or specification exists under that ID, despite the prior draft being renamed to `Dev-T13`. Update the ticket-allocation guidance in `harness/plan.md` to state this exact exception to its no-reuse rule. Do not add `Feature-T24` to the legacy-ID resolution table as a retired ID or alias, do not create a `Feature-T24` ticket in this work, and do not authorize reuse of any other historical ID.
- Keep all current ticket rows, specifications, statuses, and `Done on` values unchanged, except for Agent-T58's normal plan-row lifecycle. Do not modify archived run or lesson content. Affected workflows: Ticket Author and Auditor ID allocation, and Orchestrator plan maintenance. Prerequisites: None. Coordinate with Agent-T47 so its legacy-ID work remains intact and `Feature-T24` is not recorded as retired.
- Out of scope: the root `bugs-and-ideas.md` and the `docs/user-guide/` subtree; do not inspect or derive work from them.
- Plan-content authorization: this ticket authorizes only the Orchestrator, during Agent-T58 closeout, to update the existing ticket-classification and allocation paragraph under `## Tickets` in `harness/plan.md` with the two confirmed decisions above. Do not edit the legacy-ID resolution table, any ticket row other than Agent-T58's normal lifecycle cells, any other specification, or any archived run or lesson content. The Implementor must not edit `harness/plan.md`; no ticket is moved or renamed.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T58.md`
- `harness/tickets/done/Agent-T58.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- None. The allocation-guidance update is Orchestrator-closeout-only under the reserved `harness/plan.md` path; no ticket is moved or renamed.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None: ticket-classification and allocation guidance have no executable test harness. The Evaluator verifies the exact plan policy change and unchanged ticket rows using the manual checks below; no application build or test checks apply.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Confirm `Dev-T11` and `Dev-T13` remain in the Development table, linked to their existing completed specifications with their original titles, `done` statuses, and dates; confirm neither specification was moved, renamed, or rewritten.
- Confirm the plan's allocation guidance preserves primary-deliverable classification for new work, names Dev-T11 and Dev-T13 as the exact historical exceptions, and explicitly permits future allocation of `Feature-T24` without adding it to the retired-ID table. Confirm no other no-reuse rule or retired-ID mapping changed.
- Review the complete `harness/plan.md` diff: outside Agent-T58's normal lifecycle cells, only the authorized allocation-guidance text changes; all other rows, statuses, and dates remain unchanged. Confirm no Feature-T24 ticket or plan row is created by this ticket.

## Acceptance criteria (the Evaluator judges)

- Dev-T11 and Dev-T13 remain completed under their existing IDs, Development group, specification paths, titles, statuses, and dates; no reclassification or rename occurs.
- The plan states that Dev-T11 and Dev-T13 are owner-approved historical classification exceptions while new tickets continue to be classified by primary deliverable.
- The plan explicitly makes `Feature-T24` available for future allocation despite the earlier renamed draft. It is not listed as retired or aliased to Dev-T13, and this exception does not permit reuse of any other historical ID.
- No Feature-T24 ticket or plan row is created by this work. No archived run or lesson content changes.
- All plan rows, statuses, and `Done on` values remain unchanged except Agent-T58's normal lifecycle updates.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
