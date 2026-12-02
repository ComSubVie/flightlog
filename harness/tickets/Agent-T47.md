# Agent-T47. Restore traceability for reused Agent ticket identifiers

Draft from Compliance-03-20261202-0004; owner decision incorporated.

## Intent

The plan says IDs are never reused and Agent identifiers are retained. The original Agent-T1 to Agent-T43 specifications were deleted, and a new, unrelated `Agent-T1` was later created. The archived run `Agent-T1-20261108-1653` predates the new ticket, but the Learner groups earlier runs by exact ticket ID and timestamp, so it could treat that run as a continuation of the new ticket. The owner has decided to rename the current ticket to `Agent-T63`, retire the old `Agent-T1` identifier without a surviving specification, and never alias it to `Agent-T63`.

Source: Compliance-03-20261202-0004, report `## Findings` entry 3, at revision `eb061fd01036f5c9c7d1d2c2a3f772f768b13bb7` (pass-3 correction; pass-2 correction at `72601c2f939a08c1ccee8f833e89f9cc83dd0361`, where the mapping sentence was `harness/plan.md:120` and the table `harness/plan.md:124-130`; first drafted at `a13ee79a4eaa490dd984dd29d8e190562cf067e3`, where the mapping sentence was `harness/plan.md:107`): `harness/plan.md:17` states "never reuse an ID or overwrite a destination. Agent and Compliance identifiers are retained."; in the `### Legacy ticket ID mapping` section, `harness/plan.md:121` states "Historical run and lesson files retain their original names and IDs, which resolve to the canonical specifications below." and the table at `harness/plan.md:125-131` maps only `FL-T1` to `FL-T7`; `harness/plan.md:102` lists `[Agent-T1](Agent-T63.md)` "Record actual ticket token usage with a post-run script"; commit `ee59ce6` ("Move to da-db harness", 2026-11-11) removed the plan's Agent-T1 to Agent-T43 rows (historical citation: its parent's `harness/plan.md:19` listed `Agent-T1` "Align agent wrappers with their role contracts"), and commit `a2f43bc` ("Add Agent-T1 ticket", 2026-11-15) created the new `harness/tickets/Agent-T1.md`; the tracked folder `harness/archive/runs/Agent-T1-20261108-1653` remains; `harness/roles/learner.md:3` treats folders named `harness/archive/runs/<ticket-id>-*` with earlier timestamps as earlier legs of the same ticket.

## Scope and contract

- Owner decision: rename the current `Agent-T1` specification to `Agent-T63`. `Agent-T63` was the next unused Agent ID at refinement (the highest existing Agent ID was `Agent-T62`); verify that the destination is still free before implementation and stop for owner disposition if it is occupied. Do not select another ID silently.
- Move `harness/tickets/Agent-T1.md` to `harness/tickets/Agent-T63.md`, update its heading and self-references to `Agent-T63`, and preserve its substantive requirements. Keep its plan status `to-do` and empty `Done on` value during this work.
- Retire `Agent-T1` as a historical ID with no surviving specification. Rename the plan section `Legacy ticket ID mapping` to `Legacy ticket ID resolution`; state that each retired ID either aliases one canonical specification or has no surviving specification. Rename the table's canonical-specification column to `Resolution`, add `Agent-T1` with former path `tickets/Agent-T1.md` and resolution `No surviving specification (historical run only; do not resolve to Agent-T63)`, and do not link or alias it to `Agent-T63`. Preserve every existing `FL-T1` through `FL-T7` mapping exactly.
- Owner decision: preserve the standard Orchestrator workflow. After an Evaluator pass, the Orchestrator applies the owner-authorized plan-content update during closeout; the Implementor must not edit `harness/plan.md`. Rekey the existing Agents-table row from `Agent-T1` to `Agent-T63`, move it to the correct ID-sorted position, and point it to `tickets/Agent-T63.md`, preserving its title, `to-do` status, and empty `Done on` value. Update the `Agent-T48` plan-row title to exactly `Merged into deferred Agent-T63 token-usage work`, preserving that row's ID, `to-do` status, specification path, and empty `Done on` value. Retire `Agent-T1` in the legacy-ID section with the former path and the explicit resolution `No surviving specification`; do not provide a canonical link for that entry. Update the section wording/table heading to distinguish aliases from no-specification records, while preserving all existing FL mappings and leaving the Agent-T47 row `in-progress` with an empty `Done on` value until normal lifecycle closeout. Until Orchestrator closeout, the existing Agent-T1 and Agent-T48 plan rows remain unchanged; the Agent-T1 row's old specification link is temporarily stale after the ticket move and is not the final accepted plan state. The Orchestrator runs Compliance-03 and verifies the closeout changes before completing Agent-T47's normal lifecycle closeout; if the retired-ID mapping topic does not pass, do not mark the ticket done and report the blocker.
- Update current references to the renamed ticket in `harness/tickets/Agent-T48.md`, `harness/tickets/Dev-T20.md`, and `harness/tickets/Dev-T14.md`. In Agent-T48, update the title to `Merged into deferred Agent-T63 token-usage work`, point its current reference to `harness/tickets/Agent-T63.md`, and make clear that its requirements are merged there and it is not independently dispatched; retain its Compliance-03 source citations as historical evidence. In Dev-T20, update the current intent, target path, manual check, and acceptance wording to require the final Agent-T47 link `[Agent-T1](Agent-T63.md)`; keep its original Compliance-05 citation as historical evidence. In Dev-T14, add the owner-authorized exception for the Agent-T1-to-Agent-T63 rename and its direct references. In its frozen conversion set, map the baseline entry `harness/tickets/Agent-T1.md` to the moved document `harness/tickets/Agent-T63.md`, and update the Agent-T47 link target; all other ticket IDs, titles, requirements, and link destinations remain protected.
- The Agent-T47 source-note link uses the final destination `Agent-T63.md` with the historical visible label `Agent-T1`; it must resolve once the specification move is complete. The Implementor must not edit this ticket.
- Update topic 9 in `harness/checks/Compliance-03.md` so retired identifiers may resolve either to one exact canonical specification or to an explicit no-surviving-specification record. Require that a no-specification record is not an alias and that historical run/lesson names remain unchanged.
- Preserve the merged Agent-T1 token-collection deferral in the renamed Agent-T63 specification. It must remain undispatchable until the readiness gate passes, must not add a plan column or plan-finalization command, and must include the `reporting-no-plan-mutation` regression scenario.
- Do not change `harness/roles/learner.md`; with the active ticket renamed, exact `Agent-T63` history lookup must not include the earlier `Agent-T1-20261108-1653` folder. Do not modify, rename, or inspect the contents of archived run or lesson records.
- Agent-T47 must be resolved before Agent-T63 is dispatched. No Agent-T63 run or branch is started by this ticket. Do not change unrelated role behavior, application files, or specifications.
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

- `harness/tickets/Agent-T1.md`
- `harness/tickets/Agent-T63.md`
- `harness/tickets/Agent-T48.md`
- `harness/tickets/Dev-T20.md`
- `harness/tickets/Dev-T14.md`
- `harness/checks/Compliance-03.md`

## Mechanical checks and closeout verification

Durable automated tests:

- None: harness-documentation and ticket-identity changes; no executable behavior is introduced.

Standard project checks (retain only those that apply):

- No project build or test checks are required; this is a documentation and harness-index change with no executable behavior.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- After the Evaluator pass, update the plan mapping during Orchestrator closeout and run Compliance-03 before the closeout commit. Confirm its retired-ID mapping topic passes; report unrelated findings without expanding this ticket to fix them. The Evaluator does not review these later plan edits, so the Orchestrator must also complete the plan-specific manual verification below before marking Agent-T47 done. If the topic fails or the manual verification fails, do not complete the done closeout.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown` from the repository root with `FILES` set to exactly the repo-relative Markdown paths in that commit, review the changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts.

## One-time manual verification

- Confirm `Agent-T63` is still unused across open and completed specifications and no `harness/tickets/Agent-T63.md` destination exists before the move.
- Confirm the move leaves exactly one active specification for `Agent-T63` and none at `Agent-T1`. The plan row may still identify `Agent-T1` until Orchestrator closeout; its old specification link is an expected interim state. Verify the final single Agent-T63 row and separate no-surviving-specification entry in the closeout verification below.
- During Orchestrator closeout, verify the rekeyed Agent-T63 row, merged Agent-T48 pointer/title, and Agent-T1 no-specification record have the exact paths, titles, resolution, ordering, and preserved cells required above; confirm existing FL mappings are unchanged, and confirm the Agent-T47 row remains in-progress with an empty `Done on` until the normal closeout transition.
- After the specification move, resolve the Agent-T47 source-note link from `harness/tickets/` and confirm its target is `harness/tickets/Agent-T63.md`, with the visible historical label preserved as `Agent-T1`.
- Confirm the current-ticket references in Agent-T48, Dev-T20, and Dev-T14 agree with the new ID and that Dev-T14's exception does not weaken protections for other tickets.
- Inspect the renamed Agent-T63 deferral and `reporting-no-plan-mutation` requirement; confirm no plan-column or finalization behavior is introduced and the readiness gate is explicit.
- Using path names only, confirm `harness/archive/runs/Agent-T1-20261108-1653` remains unchanged and is not selected as an earlier run for Agent-T63. Do not read archived run or lesson contents.
- Confirm Compliance-03 topic 9 accepts the explicit no-specification record while existing FL aliases still resolve to their exact canonical specifications.

## Acceptance criteria (Evaluator and Orchestrator closeout)

- Evaluator: the current Agent-T1 specification is renamed to Agent-T63 without changing its substantive requirements, and the ID remains unique across open and completed specifications.
- Evaluator: the Agent-T47 source-note link, merged Agent-T48 pointer, Dev-T20 link target, and Dev-T14 exception reflect the approved rename while preserving unrelated requirements, identifiers, and link destinations.
- Orchestrator closeout: Agent-T1 is recorded as retired with no surviving specification and is never aliased to Agent-T63; the plan row and no-specification entry meet the exact requirements above, while the old archived run remains historical and is not part of Agent-T63 continuation history.
- Orchestrator closeout: Compliance-03 topic 9 passes for the explicit no-surviving-specification record while existing FL aliases still resolve to their exact canonical specifications.
- `harness/roles/learner.md` and archived run/lesson records remain unchanged.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
