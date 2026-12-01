# Agent-T47. Restore traceability for reused Agent ticket identifiers

Draft from Compliance-03-20261202-0004: needs Ticket Author refinement before implementation

## Intent

The plan says Agent identifiers are retained and never reused, and that historical run and lesson files resolve to canonical specifications. The original Agent-T1 to Agent-T43 specifications were deleted, and a new unrelated `Agent-T1` was created later. Archived runs named for the earlier Agent-T1 now resolve to the wrong specification, and the Learner's continuation lookup would treat them as earlier legs of the new ticket.

Source: Compliance-03-20261202-0004, report `## Findings` entry 3, at revision `a13ee79a4eaa490dd984dd29d8e190562cf067e3`: `harness/plan.md:17` states "never reuse an ID or overwrite a destination. Agent and Compliance identifiers are retained."; `harness/plan.md:107` states "Historical run and lesson files retain their original names and IDs, which resolve to the canonical specifications below."; `harness/plan.md:102` lists `[Agent-T1](tickets/Agent-T1.md)` "Record actual ticket token usage with a post-run script"; commit `ee59ce6` ("Move to da-db harness", 2026-11-11) removed the plan's Agent-T1 to Agent-T43 rows (its parent's `harness/plan.md:19` listed `Agent-T1` "Align agent wrappers with their role contracts"), and commit `a2f43bc` ("Add Agent-T1 ticket", 2026-11-15) created the new `harness/tickets/Agent-T1.md`; tracked `harness/archive/runs/Agent-T1-20261108-1653` exists; `harness/roles/learner.md:3` treats folders named `harness/archive/runs/<ticket-id>-*` with earlier timestamps as earlier legs of the same ticket.

## Scope and contract

- Decision needed before implementation; this draft does not prescribe an answer. The Ticket Author records the owner's decision before the ticket is dispatched. Competing states: the plan forbids reuse and promises historical resolution, while the current `Agent-T1` reuses a retired identifier whose historical runs remain archived. Options include renumbering the new ticket, adding a retired-ID mapping for the earlier Agent series, or recording an explicit owner exception and its effect on Learner lookup.
- After the decision, every Agent identifier used by an archived run either resolves to its own canonical specification or is documented as retired with its resolution, and a Learner run for the current open Agent ticket cannot treat runs of a different ticket as its history.
- Do not modify archived run or lesson content. Affected roles: Ticket Author (ID allocation), Learner (history lookup), Orchestrator (closeout). Prerequisites: owner decision; resolve before Agent-T1 is dispatched. Agent-T48 covers Agent-T1's stale requirements separately.
- Out of scope: the root `bugs-and-ideas.md` and the `docs/user-guide/` subtree; do not inspect or derive work from them.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T47.md`
- `harness/tickets/done/Agent-T47.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/plan.md` (retired-ID mapping or row changes only, if chosen)
- `harness/tickets/Agent-T1.md` (only if the decision renumbers it; the Ticket Author adds the exact destination path)
- `harness/roles/learner.md` (only if the decision changes history lookup)

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None: harness-documentation change with no executable behavior; state that explicitly. The Evaluator verifies the acceptance criteria by reading the exact changed lines.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- List tracked `harness/archive/runs/Agent-T*` folder names and confirm each identifier's resolution under the recorded decision; confirm the open Agent ticket's ID has no unrelated earlier run folder.

## Acceptance criteria (the Evaluator judges)

- The recorded owner decision is implemented.
- No open ticket shares an identifier with archived runs of a different ticket unless the plan documents the exception and its resolution.
- No archived run or lesson content changes.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
