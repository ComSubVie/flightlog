# Agent-T65. Apply approved pending harness lesson proposals

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Intent

The current lesson records contain approved workflow improvements, but the owning harness documents do not yet include them. Apply the 39 pending proposals listed below. Keep the existing workflow boundaries and project behavior unchanged.

The owner declined the Agent-T26 proposal because completed Agent-T52 explicitly removed the legacy-resolution section. Preserve that decision. Do not restore the section or change Agent-T26's historical specification record.

## Scope and contract

- Implement only the 39 pending proposals in Lesson provenance. Use the named owning documents and preserve each proposal's limits. Combine overlapping rules only when the resulting text satisfies every source proposal.
- Update only the application-status bullets in the 34 named lesson files. Before independent evaluation, record each pending proposal as `tracked, not applied` with this ticket link. After an independent Evaluator pass, record `applied` only with the evaluator artifact and verified owning-document evidence. Record the Agent-T26 proposal as `not applied` with the owner's decision and completed Agent-T52 as the source.
- Add this exact paragraph to the non-row prose under `## Tickets` and before `### Bugs` in `harness/plan.md`: “Preserve completed ticket specifications in the tracked `tickets/done/` directory; do not delete or move them elsewhere, since archived run records rely on them. Keep each accepted blocking child ticket in its type's table as `done`, with its specification in `tickets/done/`, after both child and parent closeout. Parent checkpoint preservation must not erase the child's identity.” This paragraph implements the Agent-T27 and Agent-T71 proposals. Do not add a legacy-ID section or make any other non-row plan edit. Do not create, delete, or edit any ticket row as part of this deliverable. The Agent-T65 row's `Status` and `Done on` changes remain exclusively Orchestrator-owned and separate from the implementation commit; leave the Orchestrator's `in-progress` lifecycle change unstaged.
- This paragraph is a narrow, ticket-specific exception to the default row-only plan-content restriction in the Implementor and Evaluator contracts. Refine both contracts only as needed to authorize and review this exact paragraph in this exact region; keep their other plan protections, role ownership, and scope rules unchanged. For this ticket only, each role may access the rest of `harness/plan.md` only to compare its bytes with the supplied snapshots; do not review or change other plan content. The Orchestrator must supply the committed-baseline SHA and snapshot path and bytes, plus the exact implementation-entry snapshot path and bytes captured after its `in-progress` edit. The Implementor must compare the authorized prose and every protected plan byte against both snapshots, account for the lifecycle hunk separately, stage only the paragraph with selective or patch staging, and leave the lifecycle hunk unstaged. Formatting must not change any other plan byte. The Orchestrator owns Agent-T65 row identity, `Status`, and `Done on` checks. The Evaluator must not inspect or assess those cells. It must compare the authorized paragraph and every other plan byte with the supplied snapshots. It must confirm by byte comparison that the implementation commit contains only the authorized paragraph and no lifecycle or other plan changes. Stop if the snapshots, byte attribution, or separation cannot be established.
- For this Agent-T65 continuation only, the owner authorized the Orchestrator to commit the existing `harness/plan.md` Agent-T65 `Status` cell transition from `failed` to `in-progress` as a continuation checkpoint. This is not a closeout or implementation change. Before the commit, the Orchestrator must confirm that the index is clean and that the only worktree change is this cell. The Orchestrator must selectively stage only this cell, inspect the complete cached diff, use the required commit trailer, and verify that the commit and clean tree contain no other changes. The Orchestrator must preserve the prior run folders and record the checkpoint SHA in a new linked continuation run. It must run continuation preflight before creating that run folder or dispatching a role. This exception applies only to the current Agent-T65 continuation.
- For archive moves, require an item-by-item pre-move link-change report, exact ticket and owner authorization for every repair, and a post-move comparison. Permit a repair only when relocation makes the link stale and the replacement resolves to the same ticket file. Keep ticket content, status, and unrelated links unchanged.
- For ticket authoring, require exact plan-cell scope, pre-dispatch plan-row identity checks, required Markdown-link resolution, editing-tool availability, affected-test scope, request and response normalization examples, and preservation of the owner's general wording in decision amendments. Add move and rename link-impact requirements to the ticket template. API validation tickets must state both runtime and generated-schema constraints without inventing a product choice.
- For Implementor and Evaluator contracts, separate bans on reading records from bans on accessing files and from explicit file-free-copy requirements. Require proof that commands, inputs, environment loading, and data sources respect the stated boundary. Use synthetic data when the ticket prohibits access to real records. Require a copy only when the ticket requires one or safe isolation cannot be proved. Also require bounded checks for relative links at reusable-template output paths.
- For Evaluator contracts, require criterion-to-evidence mapping, bounded inspection of ticket-named non-row plan content, fixture-backed byte preservation for evidence migrations, audit follow-up citation support, and schema-engine parity checks when relevant. Keep all checks limited to the ticket's named scope and required behavior.
- For Orchestrator contracts, check plan identity before status changes and dispatch, screen setup and verification commands against protected paths, name repeated human-acceptance records in sequence, record dispatch and return events when they occur, and stop before the next action if required records cannot be captured. On audit revisions, rerun handoff completeness for each retained handoff changed in that revision, plus the new handoff.
- For audit and learning contracts, compare documented layouts with prescribed source layouts, retain exact inspection and authoring-script evidence, search revised reports and handoffs for dependent claims, require distinct list-structure evidence in Compliance-04, and treat same-folder pause and resume artifacts as one Learner history.
- Add `manual-handoff-gate <run-folder> <pass>` to the manual run-tool workflow. It must run the numbered handoff through `handoff-complete.java` and immediately record the pass or failure, exit status, gate output, and timestamp in both `run.log` and `heartbeat`. Record failures before returning a nonzero command result. Do not rewrite or backdate earlier events.
- Do not change application code, product behavior, API contracts, dependencies, gate permissions, ticket requirements outside these proposals, completed ticket specifications, or historical run content.
- Prerequisites: the existing Java and Node.js tools and the repository-local Prettier executable. No new dependency is required.

### Lesson provenance

- Source: `harness/lessons/lesson-Agent-T14-20261110-1552.md`, Proposal 1.
- Source: `harness/lessons/lesson-Agent-T14-20261110-1618.md`, Proposal 1.
- Source: `harness/lessons/lesson-Agent-T14-20261110-1641.md`, Proposal 1.
- Source: `harness/lessons/lesson-Agent-T14-20261110-1719.md`, Proposal 1.
- Source: `harness/lessons/lesson-Agent-T14-20261110-1726.md`, Proposal 1.
- Source: `harness/lessons/lesson-Agent-T14-20261110-1805.md`, Proposal 1.
- Source: `harness/lessons/lesson-Agent-T27-20261110-0950.md`, Proposal 1.
- Source: `harness/lessons/lesson-Agent-T36-20261111-1117.md`, Proposal 1.
- Source: `harness/lessons/lesson-Agent-T46-20261202-1245.md`, Proposal 1.
- Source: `harness/lessons/lesson-Agent-T46-20261202-1252.md`, Proposal 1.
- Source: `harness/lessons/lesson-Agent-T46-20261202-1255.md`, Proposal 1.
- Source: `harness/lessons/lesson-Agent-T47-20261202-1307.md`, Proposal 1.
- Source: `harness/lessons/lesson-Agent-T47-20261202-1307.md`, Proposal 2.
- Source: `harness/lessons/lesson-Agent-T54-20261203-1250.md`, Proposal 1.
- Source: `harness/lessons/lesson-Agent-T58-20261202-1736.md`, Proposal 1.
- Source: `harness/lessons/lesson-Agent-T58-20261202-1759.md`, Proposal 1.
- Source: `harness/lessons/lesson-Agent-T71-20261203-0842.md`, Proposal 1.
- Source: `harness/lessons/lesson-Bug-T11-20261204-1651.md`, Proposal 1.
- Source: `harness/lessons/lesson-Bug-T9-20261112-1039.md`, Proposal 1.
- Source: `harness/lessons/lesson-Compliance-01-20261201-2244.md`, Proposal 1.
- Source: `harness/lessons/lesson-Compliance-01-20261201-2244.md`, Proposal 2.
- Source: `harness/lessons/lesson-Compliance-03-20261202-0004.md`, Proposal 1.
- Source: `harness/lessons/lesson-Compliance-03-20261202-1441.md`, Proposal 1.
- Source: `harness/lessons/lesson-Compliance-03-20261203-0902.md`, Proposal 1.
- Source: `harness/lessons/lesson-Compliance-04-20261202-0134.md`, Proposal 1.
- Source: `harness/lessons/lesson-Compliance-05-20261202-0255.md`, Proposal 1.
- Source: `harness/lessons/lesson-Dev-T12-20261201-1113.md`, Proposal 1.
- Source: `harness/lessons/lesson-Dev-T12-20261201-1113.md`, Proposal 2.
- Source: `harness/lessons/lesson-Dev-T13-20261201-1457.md`, Proposal 1.
- Source: `harness/lessons/lesson-Dev-T13-20261201-1518.md`, Proposal 1.
- Source: `harness/lessons/lesson-Dev-T13-20261201-1836.md`, Proposal 1.
- Source: `harness/lessons/lesson-Dev-T13-20261201-2117.md`, Proposal 1.
- Source: `harness/lessons/lesson-Dev-T13-20261201-2117.md`, Proposal 2.
- Source: `harness/lessons/lesson-Dev-T14-20261204-1539.md`, Proposal 1.
- Source: `harness/lessons/lesson-Feature-T20-20261123-2145.md`, Proposal 1.
- Source: `harness/lessons/lesson-Feature-T20-20261123-2154.md`, Proposal 1.
- Source: `harness/lessons/lesson-Feature-T20-20261123-2154.md`, Proposal 2.
- Source: `harness/lessons/lesson-Feature-T20-20261124-0754.md`, Proposal 1.
- Source: `harness/lessons/lesson-Feature-T20-20261124-0754.md`, Proposal 2.

### Scope-gate allowances

`harness/plan.md` is an exact implementation allowance only for the paragraph named above. It remains available to the Orchestrator for separate lifecycle closeout; this does not authorize the Implementor to edit, stage, or commit lifecycle cells. The existing gate supports this exact path declaration. Keep the existing scope-gate policy and selective-staging procedure unchanged; do not edit the gate, add gate permissions, or broaden any allowance.

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/tickets/Agent-T65.md`
- `harness/tickets/done/Agent-T65.md`

Additional Orchestrator-closeout-only paths:

- `harness/lessons/lesson-Agent-T14-20261110-1552.md`
- `harness/lessons/lesson-Agent-T14-20261110-1618.md`
- `harness/lessons/lesson-Agent-T14-20261110-1641.md`
- `harness/lessons/lesson-Agent-T14-20261110-1719.md`
- `harness/lessons/lesson-Agent-T14-20261110-1726.md`
- `harness/lessons/lesson-Agent-T14-20261110-1805.md`
- `harness/lessons/lesson-Agent-T26-20261110-1024.md`
- `harness/lessons/lesson-Agent-T27-20261110-0950.md`
- `harness/lessons/lesson-Agent-T36-20261111-1117.md`
- `harness/lessons/lesson-Agent-T46-20261202-1245.md`
- `harness/lessons/lesson-Agent-T46-20261202-1252.md`
- `harness/lessons/lesson-Agent-T46-20261202-1255.md`
- `harness/lessons/lesson-Agent-T47-20261202-1307.md`
- `harness/lessons/lesson-Agent-T54-20261203-1250.md`
- `harness/lessons/lesson-Agent-T58-20261202-1736.md`
- `harness/lessons/lesson-Agent-T58-20261202-1759.md`
- `harness/lessons/lesson-Agent-T71-20261203-0842.md`
- `harness/lessons/lesson-Bug-T11-20261204-1651.md`
- `harness/lessons/lesson-Bug-T9-20261112-1039.md`
- `harness/lessons/lesson-Compliance-01-20261201-2244.md`
- `harness/lessons/lesson-Compliance-03-20261202-0004.md`
- `harness/lessons/lesson-Compliance-03-20261202-1441.md`
- `harness/lessons/lesson-Compliance-03-20261203-0902.md`
- `harness/lessons/lesson-Compliance-04-20261202-0134.md`
- `harness/lessons/lesson-Compliance-05-20261202-0255.md`
- `harness/lessons/lesson-Dev-T12-20261201-1113.md`
- `harness/lessons/lesson-Dev-T13-20261201-1457.md`
- `harness/lessons/lesson-Dev-T13-20261201-1518.md`
- `harness/lessons/lesson-Dev-T13-20261201-1836.md`
- `harness/lessons/lesson-Dev-T13-20261201-2117.md`
- `harness/lessons/lesson-Dev-T14-20261204-1539.md`
- `harness/lessons/lesson-Feature-T20-20261123-2145.md`
- `harness/lessons/lesson-Feature-T20-20261123-2154.md`
- `harness/lessons/lesson-Feature-T20-20261124-0754.md`

Additional implementation paths:

- `harness/plan.md` (only the exact non-row paragraph authorized above; the same exact path is also included in the closeout allowance for Orchestrator-owned lifecycle changes)
- `harness/roles/archiver.md`
- `harness/roles/ticket-author.md`
- `harness/templates/ticket.md`
- `harness/roles/evaluator.md`
- `harness/roles/orchestrator.md`
- `harness/roles/implementor.md`
- `harness/scripts/run-ticket.mjs`
- `harness/scripts/run-ticket.node-test.mjs`
- `harness/checks/Compliance-01.md`
- `harness/roles/auditor.md`
- `harness/checks/Compliance-04.md`
- `harness/roles/learner.md`

## Mechanical checks

Durable automated tests:

- Extend `harness/scripts/run-ticket.node-test.mjs` to prove the new manual command runs the numbered handoff gate, records successful and failed results with output and exit status, updates both log and heartbeat, and returns a nonzero status after recording a gate failure.
- Run `node --test harness/scripts/run-ticket.node-test.mjs`.
- Run `node --check harness/scripts/run-ticket.mjs`.

Standard and scope checks:

- Harness-only change: no backend or frontend project builds or tests apply.
- Run `git diff --check`.
- Format every changed tracked Markdown file with the repository Prettier target. Do not format ignored lesson records beyond the application-status lines.
- Check the exact implementation and closeout path sets against the ticket and the supplied scope-gate inputs. Confirm `harness/plan.md` is allowed in both inputs only as the same exact path, that the existing gate is unchanged, and that no other permission is added. Keep the 34 lesson files uncommitted.
- Using the Orchestrator-supplied committed-baseline and implementation-entry snapshots, compare the complete plan bytes. Confirm the only `harness/plan.md` content in the implementation commit is the exact authorized paragraph, every other plan byte is preserved, and the separate Agent-T65 lifecycle change remains unstaged for Orchestrator closeout.
- Review every provenance entry against its source proposal. Confirm all 39 source changes appear in their named owner documents and that no application-status note says `applied` before a passing independent evaluation.

## One-time manual verification

None. The public CLI regression tests cover both gate outcomes and the run-record effects.

## Acceptance criteria

- All 39 proposals listed under Lesson provenance are present in their named owner documents. The edits preserve the boundaries and conditions stated in each proposal. The Evaluator checks the proposal-to-document mapping against the full lesson list.
- The two plan-preservation proposals change only the named non-row prose under `## Tickets` and before `### Bugs`. The Agent-T26 lesson records the owner's decision not to restore the removed legacy-ID section.
- The exact Agent-T27/Agent-T71 paragraph is the only plan content committed by the Implementor. Both role contracts authorize and review only this exception; the Orchestrator supplies the required snapshots, and all other plan bytes and rows are preserved.
- `harness/plan.md` is the only added implementation allowance, and the same exact path is available for Orchestrator closeout. Existing gate policy is unchanged. The Agent-T65 lifecycle change remains Orchestrator-owned and is not included in the implementation commit.
- The manual handoff-gate command records pass and failure results to both run records before returning. Its tests prove the actual gate output, exit status, log entry, heartbeat entry, and nonzero failure exit.
- Only the exact implementation paths and authorized plan and lesson status changes are modified. No application code, generated contract, dependency, completed ticket, or historical run content changes.
- After an independent Evaluator pass, every applied proposal names its current owning document and the evaluation evidence. The owner-declined Agent-T26 proposal remains `not applied` with the user decision as its source.
- The required tests, syntax check, scope checks, Markdown formatting, and whitespace check pass.

## Optional: Specification changes

None.
