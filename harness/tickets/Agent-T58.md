# Agent-T58. Decide the ticket types of Dev-T11 and Dev-T13

Draft from Compliance-03-20261202-0004: needs Ticket Author refinement before implementation

## Intent

The plan classifies one-off tickets by primary deliverable. Two `Dev-` tickets have primary deliverables that literally match a different type definition:

- `Dev-T11` (done) fixes how the commit-scope gate handles Orchestrator learning allowances. That is a harness gate change. Agent tickets cover agent workflow and harness changes, and tooling stays `Dev-` only when it does not primarily change the agent harness. The comparable gate change `Agent-T44` is typed Agent.
- `Dev-T13` (done) adds battery metadata recording to the application specifications, API, and UI, which is new application functionality and matches the `Feature-T<n>` definition. However, it was created as `Feature-T24` and deliberately renamed to `Dev-T13` in a commit titled as an ID correction. No retired-ID mapping records `Feature-T24`.

The owner intent behind these types is not recorded, and changing an existing ID is constrained by the non-reuse and no-overwrite rule, so this is an owner decision.

Source: Compliance-03-20261202-0004, report `## Findings` entry 15, at revision `eb061fd01036f5c9c7d1d2c2a3f772f768b13bb7` (pass-3 correction; first drafted at `72601c2f939a08c1ccee8f833e89f9cc83dd0361`): `harness/plan.md:17` states "`Agent-T<n>` for agent workflow/harness changes, `Feature-T<n>` for new application functionality", "`Dev-T<n>` for development infrastructure/tooling", "Classify by primary deliverable", and "never reuse an ID or overwrite a destination"; `harness/roles/implementor.md:1` states "tooling remain `Dev-` when they do not primarily change the agent harness"; `harness/plan.md:55` lists Dev-T11 "Fix exact Orchestrator learning closeout allowances" and `harness/tickets/done/Dev-T11.md:5` states "The commit-scope gate already accepts a valid flat `learnings/orchestrator/*.md` path as a built-in changed path, but rejects that same path when it appears as an exact ticket-declared allowance"; `harness/plan.md:103` lists Agent-T44 "Allow verified active-run ledger edits at revision preflight", whose `harness/tickets/done/Agent-T44.md:13` assigns a scope-gate extension to `harness/gates/commit-scope.java`; `harness/plan.md:57` lists Dev-T13 "Record optional battery metadata and unknown lifetime cycles", and `harness/tickets/done/Dev-T13.md:5` states "Let battery managers record available battery metadata"; commit `0efe9dd` ("Add Feature-T24 ticket", 2026-11-30) added the specification as Feature-T24, and commit `dae02b7` ("Correct Dev-T13 ticket ID and charge-count requirements", 2026-11-30) renamed `harness/tickets/Feature-T24.md` to `harness/tickets/Dev-T13.md` and replaced the Feature-T24 plan row with a Dev-T13 row; `grep -n Feature-T24 harness/plan.md` returns nothing.

## Scope and contract

- Decision needed before implementation; this draft does not prescribe an answer. The Ticket Author records the owner's decision before the ticket is dispatched. Competing states: the plan's literal type definitions point to Agent for Dev-T11 and Feature for Dev-T13, while the existing IDs are recorded as done, and Dev-T13's type was deliberately changed from Feature. Decisions required: (a) whether each ticket keeps its type as an accepted historical classification or is renamed; (b) for any rename, how the earlier ID stays resolvable without reusing an ID or overwriting a destination; (c) whether `Feature-T24`, which no specification or mapping now records, counts as retired for future allocation.
- After the decision, the plan, the affected specifications, and any retired-ID record agree with the recorded decision, and no ID is reused or destination overwritten.
- Do not modify archived run or lesson content. Affected roles: Ticket Author (ID allocation and refinement), Orchestrator (closeout). Prerequisites: owner decision. Coordinate with Agent-T47, which concerns reuse of deleted Agent identifiers.
- Out of scope: the root `bugs-and-ideas.md` and the `docs/user-guide/` subtree; do not inspect or derive work from them.
- This draft authorizes no `harness/plan.md` edit and no ticket move or rename. Any plan row, mapping, or ticket-location change needs an exact authorization that meets `harness/roles/implementor.md:35`, or a named authorized owner, recorded during refinement.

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

- None. If the decision renames a specification or adds a record of retired IDs, the Ticket Author adds the exact source and destination paths before dispatch.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None: harness-documentation change with no executable behavior; state that explicitly. The Evaluator verifies the acceptance criteria by reading the exact changed lines.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Confirm that Dev-T11 and Dev-T13, or any IDs the decision renames them to, resolve as the recorded decision specifies. Only for an ID that the decision chooses to retire or map, which may or may not include `Feature-T24`, confirm that it resolves through the record the decision names; do not require a mapping or retired-ID record that the decision does not choose. Confirm that no new or renamed specification reuses an ID used by an earlier specification, and that no destination was overwritten.

## Acceptance criteria (the Evaluator judges)

- The recorded owner decision is implemented.
- Dev-T11, Dev-T13, and any renamed or retired ID resolve as the decision records, without ID reuse or destination overwrite.
- No archived run or lesson content changes, and no status or `Done on` value changes unless an authorized owner makes it as recorded.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
