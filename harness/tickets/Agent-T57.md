# Agent-T57. Keep plan row titles synchronized with specification titles

Draft from Compliance-03-20261202-0004: needs Ticket Author refinement before implementation

## Intent

Plan rows display each ticket's title, and other tickets treat specification titles as the plan labels, but the Ticket Author may not edit an existing plan row when a refinement retitles a specification. The Feature-T8 row and specification titles now differ, and the Bug-T9 row had the same drift before this audit fixed it.

Source: Compliance-03-20261202-0004, report `## Findings` entry 13, at revision `a13ee79a4eaa490dd984dd29d8e190562cf067e3`: `harness/roles/ticket-author.md:61` states "This is the only plan edit you may make; do not change any other row, status, or completion date."; `harness/tickets/Dev-T14.md:11` states ticket titles "are the labels used by `harness/plan.md`"; `harness/plan.md:76` lists Feature-T8 as "Integrate and verify complete backups and flight history transfers" while `harness/tickets/done/Feature-T8.md:1` is "# Feature-T8. Import and export complete backups and flight history"; commit `59a8c74` changed only the plan row title; commit `d1a27f9` retitled `Bug-T9` without updating its row.

## Scope and contract

- Decision needed before implementation; this draft does not prescribe an answer. The Ticket Author records the owner's decision before the ticket is dispatched. Competing states: for Feature-T8 the plan row was deliberately retitled during a split while the specification kept its original title; it is not objectively clear which title is canonical. The owner must also decide which role updates a plan row title when a refinement retitles a specification.
- After the decision, every plan row title equals its specification's title, and the responsible role contract permits exactly that title-cell update without allowing status or date changes.
- Prerequisites: owner decision. Coordinate with open Dev-T14, which keeps ticket titles unchanged.
- Out of scope: the root `bugs-and-ideas.md` and the `docs/user-guide/` subtree; do not inspect or derive work from them.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T57.md`
- `harness/tickets/done/Agent-T57.md`

Additional Orchestrator-closeout-only paths:

- `harness/plan.md` Feature-T8 title cell, only if the decision changes the row title.

Additional implementation paths:

- `harness/roles/ticket-author.md`
- `harness/tickets/done/Feature-T8.md` (only if the decision changes the specification title)

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None: harness-documentation change with no executable behavior; state that explicitly. Run a bounded comparison of every plan row title against the first line of its linked specification and record zero mismatches.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Compare every plan row title with its specification title.

## Acceptance criteria (the Evaluator judges)

- The recorded owner decision is implemented.
- Every plan row title equals its linked specification title.
- No status or `Done on` value changes.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
