# Agent-T47. Restore traceability for reused Agent ticket identifiers

Draft from Compliance-03-20261202-0004: needs Ticket Author refinement before implementation

## Intent

The plan says IDs are never reused and Agent identifiers are retained. The original Agent-T1 to Agent-T43 specifications were deleted, and a new unrelated `Agent-T1` was created later. A tracked archived run named for the earlier Agent-T1 remains. Its name now matches the new ticket's ID, and the Learner's continuation lookup matches run folders by exact ticket ID and earlier timestamp, so it could treat that run as an earlier leg of the new ticket. The plan's legacy mapping, which says historical files resolve to canonical specifications, lists only seven retired `FL-` IDs; it does not cover the earlier Agent series.

Source: Compliance-03-20261202-0004, report `## Findings` entry 3, at revision `eb061fd01036f5c9c7d1d2c2a3f772f768b13bb7` (pass-3 correction; pass-2 correction at `72601c2f939a08c1ccee8f833e89f9cc83dd0361`, where the mapping sentence was `harness/plan.md:120` and the table `harness/plan.md:124-130`; first drafted at `a13ee79a4eaa490dd984dd29d8e190562cf067e3`, where the mapping sentence was `harness/plan.md:107`): `harness/plan.md:17` states "never reuse an ID or overwrite a destination. Agent and Compliance identifiers are retained."; in the `### Legacy ticket ID mapping` section, `harness/plan.md:121` states "Historical run and lesson files retain their original names and IDs, which resolve to the canonical specifications below." and the table at `harness/plan.md:125-131` maps only `FL-T1` to `FL-T7`; `harness/plan.md:102` lists `[Agent-T1](tickets/Agent-T1.md)` "Record actual ticket token usage with a post-run script"; commit `ee59ce6` ("Move to da-db harness", 2026-11-11) removed the plan's Agent-T1 to Agent-T43 rows (historical citation: its parent's `harness/plan.md:19` listed `Agent-T1` "Align agent wrappers with their role contracts"), and commit `a2f43bc` ("Add Agent-T1 ticket", 2026-11-15) created the new `harness/tickets/Agent-T1.md`; tracked `harness/archive/runs/Agent-T1-20261108-1653` exists; `harness/roles/learner.md:3` treats folders named `harness/archive/runs/<ticket-id>-*` with earlier timestamps as earlier legs of the same ticket.

## Scope and contract

- Decision needed before implementation; this draft does not prescribe an answer. The Ticket Author records the owner's decision before the ticket is dispatched. Competing states: the plan forbids ID reuse, while the current `Agent-T1` reuses an earlier Agent identifier whose historical run remains archived and is not covered by the FL-only legacy mapping. Options include renumbering the new ticket, adding a retired-ID mapping for the earlier Agent series, or recording an explicit owner exception and its effect on Learner lookup.
- After the decision, the earlier and current Agent-T1 work are distinguishable in the way the decision records. If the decision keeps the current identifier, it also records how Learner continuation lookup treats the earlier run, either as a change to the owning document or as an accepted limitation.
- This draft authorizes no `harness/plan.md` edit. If the decision needs a plan change, such as a retired-ID mapping or a row change, refinement must add an exact authorization that meets `harness/roles/implementor.md:35` or name the authorized owner.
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

- List tracked `harness/archive/runs/Agent-T*` folder names and confirm each identifier's resolution under the recorded decision. If the selected remedy removes the shared identifier (for example by renumbering the open ticket), confirm that the open Agent ticket's ID has no unrelated earlier run folder. If the selected remedy keeps a shared identifier (for example through a retired-ID mapping or an accepted exception), confirm instead that each remaining shared identifier is one the decision names and that its resolution and Learner lookup treatment are documented where the decision states.

## Acceptance criteria (the Evaluator judges)

- The recorded owner decision is implemented.
- No open ticket shares an identifier with archived runs of a different ticket, unless the recorded decision accepts that exception and states where it is documented and how it is resolved.
- If the decision changes Learner history lookup, the change is in `harness/roles/learner.md`; otherwise that file is unchanged.
- No archived run or lesson content changes.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
