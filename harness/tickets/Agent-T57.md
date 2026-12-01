# Agent-T57. Decide the Feature-T8 title and ownership of plan row titles

Draft from Compliance-03-20261202-0004: needs Ticket Author refinement before implementation

## Intent

Plan rows display each ticket's title, and Dev-T14 treats specification titles as the plan labels. However, the Ticket Author may not edit an existing plan row when a refinement retitles a specification. The Feature-T8 row title and specification title now differ. The Bug-T9 row also differed from its refined specification title until this audit fixed it.

Source: Compliance-03-20261202-0004, report `## Findings` entry 13, at revision `72601c2f939a08c1ccee8f833e89f9cc83dd0361` (pass-2 correction; first drafted at `a13ee79a4eaa490dd984dd29d8e190562cf067e3`, where the same lines hold the same text): `harness/roles/ticket-author.md:61` states "This is the only plan edit you may make; do not change any other row, status, or completion date."; `harness/tickets/Dev-T14.md:11` states ticket titles "are the labels used by `harness/plan.md`"; `harness/plan.md:76` lists Feature-T8 as "Integrate and verify complete backups and flight history transfers" while `harness/tickets/done/Feature-T8.md:1` is "# Feature-T8. Import and export complete backups and flight history"; commit `59a8c74` ("Split Feature-T8 into multiple features", 2026-11-17) changed the Feature-T8 plan row title as part of a broader split that also changed `harness/commit-messages.md`, four role contracts, and the body of `harness/tickets/Feature-T8.md` (not its title line), and added `harness/tickets/Feature-T10.md` to `harness/tickets/Feature-T17.md`; commit `d1a27f9` ("Refine Bug-T9 ticket", 2026-11-12) changed only `harness/tickets/Bug-T9.md`, refining the specification including its title, without updating the plan row.

## Scope and contract

- Decision needed before implementation; this draft does not prescribe an answer. The Ticket Author records the owner's decision before the ticket is dispatched. Competing states: for Feature-T8 the plan row was deliberately retitled during a split while the specification kept its original title; it is not objectively clear which title is canonical. The owner must also decide whether plan row titles must match specification titles and, if so, which role may update a row title cell and when.
- After the decision, the Feature-T8 row and specification titles are consistent with the recorded decision, and any role permission the decision adds is limited to what it states. This draft does not choose a synchronization policy.
- This draft authorizes no `harness/plan.md` edit. A row-title change needs an exact authorization that meets `harness/roles/implementor.md:35` (naming the table, row, and title cell) or a named authorized owner, recorded during refinement.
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

- None.

Additional implementation paths:

- `harness/roles/ticket-author.md` (only if the decision changes which role may update a row title)
- `harness/tickets/done/Feature-T8.md` (only if the decision changes the specification title)

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None: harness-documentation change with no executable behavior; state that explicitly. If the decision adopts a row-title synchronization rule, run a bounded comparison of every plan row title against the first line of its linked specification and record the result against that rule.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Compare the Feature-T8 row title and specification title with the recorded decision, and read any changed role text against the decided permission.

## Acceptance criteria (the Evaluator judges)

- The recorded owner decision is implemented.
- The Feature-T8 row and specification titles match the recorded decision.
- Any role permission change matches the recorded decision exactly.
- No status or `Done on` value changes.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
