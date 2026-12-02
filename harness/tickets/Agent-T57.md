# Agent-T57. Decide the Feature-T8 title and ownership of plan row titles

## Intent

The ticket specification heading is the canonical title; its plan row displays that title. The Orchestrator currently has no explicit authority to synchronize an existing row's title cell when a ticket scope authorizes it. Feature-T8's plan row differs from its completed specification heading and needs a bounded correction.

Source: Compliance-03-20261202-0004, report `## Findings` entry 13, at revision `72601c2f939a08c1ccee8f833e89f9cc83dd0361` (pass-2 correction; first drafted at `a13ee79a4eaa490dd984dd29d8e190562cf067e3`, where the same lines hold the same text): `harness/roles/ticket-author.md:61` states "This is the only plan edit you may make; do not change any other row, status, or completion date."; `harness/tickets/Dev-T14.md:11` states ticket titles "are the labels used by `harness/plan.md`"; `harness/plan.md:76` lists Feature-T8 as "Integrate and verify complete backups and flight history transfers" while `harness/tickets/done/Feature-T8.md:1` is "# Feature-T8. Import and export complete backups and flight history"; commit `59a8c74` ("Split Feature-T8 into multiple features", 2026-11-17) changed the Feature-T8 plan row title as part of a broader split that also changed `harness/commit-messages.md`, four role contracts, and the body of `harness/tickets/Feature-T8.md` (not its title line), and added `harness/tickets/Feature-T10.md` to `harness/tickets/Feature-T17.md`; commit `d1a27f9` ("Refine Bug-T9 ticket", 2026-11-12) changed only `harness/tickets/Bug-T9.md`, refining the specification including its title, without updating the plan row.

## Scope and contract

- The exact first-line title in an authoritative ticket specification is canonical. The corresponding plan row's `Specification` cell mirrors it exactly; the plan row is not an independent title.
- Only the Orchestrator may synchronize an existing plan-row title, and only when the authoritative ticket scope names the existing table/group, ticket ID, `Specification` cell, and exact replacement title. Make the edit during that ticket's closeout. Preserve the row's `Status` and `Done on` cells and every other plan row and cell. Do not infer authorization, update titles in bulk, or grant the Implementor or Ticket Author permission to edit existing plan rows.
- This ticket explicitly authorizes the Orchestrator, during Agent-T57 closeout, to update only the `Specification` cell in the `Features` table row for `Feature-T8` from `Integrate and verify complete backups and flight history transfers` to the canonical specification heading `Import and export complete backups and flight history`. Do not edit the completed Feature-T8 specification or change its row's `Status` or `Done on` values.
- Preserve Dev-T14's requirement that its conversion leave ticket titles unchanged. No title change to a ticket specification is in scope. Prerequisites: None.
- Out of scope: the root `bugs-and-ideas.md` and the `docs/user-guide/` subtree; do not inspect or derive work from them.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T57.md`
- `harness/tickets/done/Agent-T57.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- None. `harness/roles/orchestrator.md` is within the built-in changed-path allowlist. The exact Feature-T8 row-cell update is Orchestrator-closeout-only under the reserved `harness/plan.md` path.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None: role-prompt behavior has no executable test harness. The Evaluator verifies the exact Orchestrator permission and the bounded Feature-T8 plan-row change below; no application build or test checks apply.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Compare the Feature-T8 plan-row `Specification` cell with the first-line title of its linked completed specification. Verify the plan diff changes only that cell for Feature-T8, preserves its `Status` and `Done on` cells and all other rows, and separately permits Agent-T57's normal lifecycle updates.
- Read the Orchestrator contract and confirm title synchronization requires explicit scope naming the exact existing group, ticket ID, cell, and replacement title; confirm it prohibits edits to status/date or other rows and does not grant this permission to the Implementor or Ticket Author.
- Confirm the Feature-T8 specification title and Dev-T14's title-preservation requirement remain unchanged.

## Acceptance criteria (the Evaluator judges)

- The completed Feature-T8 specification remains titled `Import and export complete backups and flight history`, and its plan row's `Specification` cell matches that title exactly.
- The Orchestrator contract permits synchronization only for an existing row and only when the authoritative ticket scope names its group, ticket ID, exact `Specification` cell, and replacement title. The permission does not allow changes to `Status`, `Done on`, other rows, or an unlisted title; the Implementor and Ticket Author gain no existing-row editing permission.
- The Feature-T8 plan row's `Status` and `Done on` values and every other plan row and cell remain unchanged, except Agent-T57's normal plan-row lifecycle updates during this ticket's closeout.
- The Feature-T8 specification heading and Dev-T14's title-preservation requirement remain unchanged.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
