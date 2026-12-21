# Agent-T89. Restore Orchestrator and Implementor cores to their recorded word targets

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

For a tool-managed full-lane Agent ticket, use this exact execution profile.

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "harness/roles/orchestrator.md",
    "harness/roles/procedures/orchestrator/recovery.md",
    "harness/roles/procedures/orchestrator/human-acceptance.md",
    "harness/roles/procedures/orchestrator/manual-run.md",
    "harness/roles/implementor.md",
    "harness/roles/procedures/implementor/browser-and-ui.md",
    "harness/token-usage-backlog.md"
  ],
  "checks": [
    {
      "cwd": ".",
      "argv": ["java", "harness/gates/commit-scope.java", "--self-test"]
    },
    {
      "cwd": ".",
      "argv": ["java", "harness/gates/preflight.java", "--self-test"]
    }
  ]
}
```

## Intent

The Orchestrator and Implementor contracts were split into mandatory cores and conditional procedures in Agent-T70, Agent-T72, and Agent-T75. Later guidance additions grew both cores past their recorded word targets. Item 3 of [the token-usage backlog](../../token-usage-backlog.md) records that the Orchestrator core and the Implementor core exceed their targets. Every full-lane Orchestrator or Implementor run now loads more mandatory core text than the recorded targets allow.

Restore both cores to the recorded targets by moving only genuinely conditional rules from each core into existing matching procedures. Keep every rule that applies to every run, or to situations that no single procedure trigger covers, in the core. After implementation, record the new measurements and the owner decision about the remaining unsplit roles in the backlog.

Authoring baseline, measured with `wc -w` on the current HEAD: `harness/roles/orchestrator.md` core is 7,931 words; `harness/roles/procedures/orchestrator/tool-run.md` is 1,140 words; the core plus `tool-run.md` is 9,071 words; `harness/roles/implementor.md` core is 3,410 words; `harness/roles/procedures/implementor/tool-run.md` is 539 words; the core plus `tool-run.md` is 3,949 words. `harness/roles/archiver.md` is 1,834 words, `harness/roles/learner.md` is 1,423 words, and `harness/roles/lightweight.md` is 759 words.

Affected roles and surfaces: the full-lane Orchestrator and Implementor contracts, the selected Orchestrator and Implementor procedures that receive moved rules, and item 3 of [the token-usage backlog](../../token-usage-backlog.md). No report source exists for this ticket.

## Scope and contract

- This is a full-lane, tool-managed Agent ticket with `changeClass: standard`. Change only the seven exact implementation paths in the execution profile. Do not change any other file during implementation.
- Do not change other role contracts or wrappers, application code, product behavior, API contracts, generated files, dependencies, gate or runner behavior, ticket status rules, `harness/README.md`, other ticket specs, policy, lesson files, or other backlog rows or sections. Do not resolve unrelated ambiguities. Do not create a new procedure file.
- Owner decision recorded by this ticket: the Archiver, Learner, and Lightweight contracts stay unsplit. Each is smaller than every recorded core target and has no split target. Record this decision in item 3 of [the token-usage backlog](../../token-usage-backlog.md) as part of this ticket. Do not create a separate ticket for the decision.
- Prerequisites: None.

### Size targets and pre-sizing record

- The recorded targets remain unchanged: `harness/roles/orchestrator.md` has at most 7,200 words and the core plus `harness/roles/procedures/orchestrator/tool-run.md` has at most 8,500 words together; `harness/roles/implementor.md` has at most 3,400 words and the core plus `harness/roles/procedures/implementor/tool-run.md` has at most 4,000 words together.
- Do not drop or weaken any rule to meet a target. A target met only by moving a shared rule to a procedure is not met.
- Pre-sizing record, completed at authoring on the measured baseline: the Orchestrator core baseline is 7,931 words. The baseline rule groups that stay in the mandatory core measure: header, routing, role identity, lane precedence, selector table, and selector rules, 802 words; preflight, ticket resolution, draft-marker and merged-pointer checks, branch creation, closeout and merge requirements, and the commit-message contract, 1,480 words; technical learning capture, reconciliation, and closeout learning-topic handling, 504 words; Learner dispatch and proposal status, 326 words; and the remaining run-records, dispatch, ledger and status ownership, run-log, heartbeat, Metrics, verdict-loop, return-block, model-tier, and other shared rules, 4,098 words after the candidate clauses below are excluded from the section's 4,819 baseline words. The retained core total is bounded at about 7,210 words before link and cross-reference edits and meaning-preserving tightening, against the recorded target of 7,200 words. The Implementor core baseline is 3,410 words. Its retained rule groups measure: header, routing, selector table, and selector rules, 862 words; scope and constraints, 1,117 to 1,201 words after candidate clauses are excluded from the section's 1,287 baseline words; completion checks and commit, 985 words; and handoff and its fixed headings, 276 words. The retained core total is bounded at 3,240 to 3,324 words, against the recorded target of 3,400 words.
- If the final measured count exceeds a target because only a shared rule could reduce it further, report the measured count and the exact blocking rules in the handoff and stop for owner refinement. Do not exceed a target silently and do not claim a target is met.
- Post-implementation counts belong only in the handoff and the backlog item 3 update, not in this ticket.

### Candidate procedure destinations and exact triggers

Move a rule only when its destination procedure loads in every situation where the rule applies, using the exact selector trigger below. If no single matching procedure loads for all those situations, keep the rule in the core and record why in the rule inventory. The core and every selected procedure must agree; a procedure must not conflict with or override the core.

- `harness/roles/procedures/orchestrator/recovery.md`, exact trigger: "The run is failed, stopped, or interrupted; the caller asks to continue a failed or stopped ticket; a merge is pending or conflicted; WIP checkpoint recovery is requested; the owner requests replacing a tool-managed full-lane run after a `revise` verdict; or a role dispatch fails." Candidate clauses: the stopped-run ending paragraph beginning `If you must end a ticket run after the run folder exists and before closeout` (153 words); the failed-closeout paragraph beginning `After the run folder exists, any role failure, denied required action, failed gate that cannot be corrected, or exhausted revise cycle` (99 words), only if the trigger loads when that failure decides the closeout; and the role-dispatch-failure sentences in the paragraph beginning `If a dispatched role reports that no supported editing tool is exposed` (155 words including the missing coordinator role-dispatch capability sentence).
- `harness/roles/procedures/orchestrator/human-acceptance.md`, exact trigger: "An `awaiting-human` verdict or pause, a human-acceptance record, a verification-only continuation, a human-decision amendment, an owner requirement change, a paused tool-managed ticket amendment, or an explicit human-acceptance SHA gate." Candidate clauses: the sentence beginning "Pause as `awaiting-human` with the pause kind `decision`:" inside the paragraph beginning "Decision gate (before every Implementor dispatch, first pass and revise)." (93 words); the tool-capability pause sentences in the paragraph beginning `If a dispatched role reports that no supported editing tool is exposed` (112 words, with the missing coordinator capability sentence either here or in `recovery.md`); and the paused-run sentence beginning `A paused run is not terminal` (16 words). Keep the pre-dispatch decision scan, the do-not-dispatch rule, and the direct pre-dispatch stop sentence beginning `Before branch, run-folder, or ledger creation` in the core.
- `harness/roles/procedures/orchestrator/manual-run.md`, exact trigger: "The ticket has no execution profile, or the run is an owner-authorized manual recovery of a stopped tool-managed run whose ticket keeps an execution profile." Candidate clauses: the manual-only ticket-move and relative-link repair sentences inside the paragraph beginning "Run artifacts under `harness/runs/<run-id>/` are local records and are ignored by Git.", beginning `When setting a ticket to done, move its specification` and ending `Do not move failed or awaiting-human tickets; they remain open at the root ticket path.` (181 words); and the failed-or-paused ledger sentence beginning `For failed or paused runs, commit the tracked ledger update` (24 words), only where the matching state procedure loads. Keep every shared done-closeout obligation, such as moving a done ticket and repairing its links, in the core when it applies to both lanes.
- `harness/roles/procedures/implementor/browser-and-ui.md`, exact trigger: "The ticket requires or reports browser, UI, document-preview, download, filename-safety, keyboard, CDP-trace, browser-archive, missing-UI-message, or edit-and-cancel verification." Candidate clauses in the paragraph beginning `` `harness/plan.md` and `harness/runs/` are written by the Orchestrator during the run. ``: the Chrome/macOS host diagnostics sentences beginning `Treat identifiable Chrome/macOS host diagnostics` (86 words), and the screenshot evidence sentences beginning `Store screenshots and other manual-verification evidence` (84 words) only if the trigger covers every manual-verification evidence situation the sentences address.
- Rules with no single matching trigger stay in the core even when they are event-conditional. Examples in the current core include the Evaluator verdict-conflict supplement, the Evaluator artifact-write fallback, the protected owner source file rule, the split-role-contract scope-readiness sentence, and the generated user-guide capture and API-inventory scope checks. Record such decisions in the rule inventory.

### Rule preservation and traceability

- Preserve every existing obligation in meaning. Reworded or relocated rules keep the same requirement and scope. Do not add new policy or resolve unrelated ambiguities. Rewrite positional references such as "above" or "below" as explicit file links when needed so each rule stays valid after the move.
- Write an ignored run-folder rule inventory at `harness/runs/<run-id>/rule-inventory.md` and reference it from the handoff. Account for every moved sentence or obligation with its baseline opening words, the destination file and heading, the disposition (`moved verbatim`, `reworded` with the reason, or `split` with every destination), the exact procedure-table trigger quoted or named (not a broader paraphrase), and the situations that load the destination.
- Verify by exact-line comparison that any rule or sentence claimed `moved verbatim` matches its destination byte for byte. Do not drop any inventory row.
- Confirm that no loaded procedure relies on unloaded text and that no moved rule is duplicated across independently loaded procedures. When moved text joins a procedure that already states a related obligation, reconcile it with that obligation and record the destination and disposition.
- Verify that every relative Markdown link in every changed file resolves from that file's own directory. Keep each core's selector table, exact load triggers, content summaries, and relative links consistent with the changed procedures.

### Backlog update

- After the implementation meets both roles' targets, measure both roles with `wc -w` and update item 3 in both `Remaining original recommendations` and `Concrete gaps and safety conditions` in [the token-usage backlog](../../token-usage-backlog.md). Append the post-implementation measured values for the Orchestrator and Implementor cores and their core plus `tool-run.md` totals, and record the owner decision that the Archiver, Learner, and Lightweight contracts stay unsplit with no split target.
- If all remaining item 3 work is complete, record item 3 as done or implemented in both rows instead of keeping stale remaining-work text. Keep the pre-sizing safety condition text. Do not disturb other backlog rows or sections.

### Review scenarios

Require the Implementor handoff and the Evaluator check to walk through at least these scenarios. Name a concrete example ticket, or the check ID for an audit, and quote the exact matching selector trigger for every loaded procedure in each scenario.

- R1 ordinary tool-managed full-lane Orchestrator run: example Agent-T88 ([done ticket](../done/Agent-T88.md), explicit execution profile). It loads the core and `procedures/orchestrator/tool-run.md` under the exact trigger "The current run is a tool-managed full-lane run with an explicit execution profile; for an owner-authorized manual recovery, only the preserved stopped run stays tool-managed." and no other Orchestrator procedure.
- R2 manual full-lane Orchestrator run: example Agent-T44 ([done ticket](../done/Agent-T44.md), no execution profile). It loads the core and `procedures/orchestrator/manual-run.md` under the exact trigger "The ticket has no execution profile, or the run is an owner-authorized manual recovery of a stopped tool-managed run whose ticket keeps an execution profile." and no other Orchestrator procedure.
- R3 audit run: example Compliance-03 ([check definition](../../checks/Compliance-03.md)). It loads the core and `procedures/orchestrator/audit.md` under the exact trigger "One or more supplied IDs resolve to checks under `harness/checks/`.".
- R4 stopped, failed, or interrupted run: example Feature-T37 ([done ticket](../done/Feature-T37.md), whose stopped run and continuation are recorded in the `tool-managed-profile-path-boundaries` learning). It loads the core and `procedures/orchestrator/recovery.md` under the exact trigger "The run is failed, stopped, or interrupted; the caller asks to continue a failed or stopped ticket; a merge is pending or conflicted; WIP checkpoint recovery is requested; the owner requests replacing a tool-managed full-lane run after a `revise` verdict; or a role dispatch fails.". Verify that every rule moved to `recovery.md` loads in each situation where that rule applies; keep it in the core otherwise.
- R5 awaiting-human pause or human-acceptance record: example Feature-T35 ([done ticket](../done/Feature-T35.md), whose pause created a human-acceptance record). It loads `procedures/orchestrator/human-acceptance.md` under the exact trigger "An `awaiting-human` verdict or pause, a human-acceptance record, a verification-only continuation, a human-decision amendment, an owner requirement change, a paused tool-managed ticket amendment, or an explicit human-acceptance SHA gate.". Verify that every moved pause or human-acceptance rule loads in each situation where it applies.
- R6 ticket-assigned gate extension, plan-content exception, or closeout-only allowance refinement: example Agent-T75 ([done ticket](../done/Agent-T75.md), which has a `Ticket-assigned gate extensions` list). It loads `procedures/orchestrator/gate-exceptions.md` under the exact trigger "The ticket has a `Ticket-assigned gate extensions` list, authorizes a plan-content exception, or needs a closeout-only allowance refinement.".
- R7 blocking child: example Dev-T2 ([done ticket](../done/Dev-T2.md), which was blocked by a separate blocking ticket before it resumed). It loads `procedures/orchestrator/blocking-child.md` under the exact trigger "A blocking child is discovered, proposed, or active, or a suspended parent is resumed.".
- R8 browser, UI, or browser-check Implementor ticket: example Feature-T37 ([done ticket](../done/Feature-T37.md), which required UI layout changes and `npm run browser-check`). It loads `procedures/implementor/browser-and-ui.md` under the exact trigger "The ticket requires or reports browser, UI, document-preview, download, filename-safety, keyboard, CDP-trace, browser-archive, missing-UI-message, or edit-and-cancel verification.". Verify that every moved browser or evidence rule loads in each situation where it applies.
- R9 tool-managed full-lane Implementor run: example Agent-T88 ([done ticket](../done/Agent-T88.md), explicit execution profile). It loads the core and `procedures/implementor/tool-run.md` under the exact trigger "The run is a tool-managed full-lane run with an explicit execution profile; for an owner-authorized manual recovery, only the preserved stopped run stays tool-managed.".
- R10 manual Implementor run without an execution profile: example Agent-T44 ([done ticket](../done/Agent-T44.md)). It loads the core and the other matching procedures, and not `procedures/implementor/tool-run.md`.
- R11 combined triggers and fail-closed behavior: example Agent-T75 ([done ticket](../done/Agent-T75.md), a tool-managed ticket with a `Ticket-assigned gate extensions` list) loads the union of `procedures/orchestrator/tool-run.md` and `procedures/orchestrator/gate-exceptions.md` for the Orchestrator. Combined triggers load the union of all matching procedures. An unknown, ambiguous, or missing trigger state, or a missing or unreadable procedure file, still fails closed. No loaded procedure depends on text in an unloaded procedure.

### Lesson provenance

- None.

### Scope-gate allowances

For a full execution, list every exact implementation path the ticket requires outside the built-in commit-scope allowlist. Each path must already be declarable by the gate. This ticket assigns no gate extensions and requires no gate-source change. An allowance does not grant an Implementor permission to edit a lifecycle file.

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T89.md`
- `harness/tickets/done/Agent-T89.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/roles/orchestrator.md`
- `harness/roles/procedures/orchestrator/recovery.md`
- `harness/roles/procedures/orchestrator/human-acceptance.md`
- `harness/roles/procedures/orchestrator/manual-run.md`
- `harness/roles/implementor.md`
- `harness/roles/procedures/implementor/browser-and-ui.md`
- `harness/token-usage-backlog.md`

All seven paths are already supported exact declarations in [the commit-scope gate](../../gates/commit-scope.java). None is built-in, so each appears in both the execution profile and the additional implementation paths. No path needs a new gate entry. The selected procedure paths whose rules may change are `harness/roles/procedures/orchestrator/recovery.md`, `harness/roles/procedures/orchestrator/human-acceptance.md`, `harness/roles/procedures/orchestrator/manual-run.md`, and `harness/roles/procedures/implementor/browser-and-ui.md`.

## Mechanical checks

For full execution, the Implementor runs these checks and the independent Evaluator reruns them. The profile checks add to the runner's automatic checks. They do not replace the required reviews or acceptance criteria. Documentation- and harness-only changes require no application build or test checks; state that explicitly.

Required commands, all from the repository root:

- `java harness/gates/commit-scope.java --self-test`: exits 0.
- `java harness/gates/preflight.java --self-test`: exits 0.

Durable automated tests:

- None. The deliverable is role-contract prose that an agent interprets, so no durable application test can observe it. The gate self-tests above and the required reviews are the applicable automated and manual checks.

Required review:

- Confirm `frontend/node_modules/.bin/prettier` is available. Run `make -o install format-markdown FILES="<exact repo-relative Markdown paths changed in the commit>"`, review the exact changed-file list, and run `git diff --check` and `git diff --cached --check`.
- Check that every relative Markdown link in each changed Markdown file resolves from that file's own directory. Record the result.
- Run `git diff --name-only <baseline>..<implementation>` and confirm it contains only the seven profile paths. At closeout, the ticket move and ledger update add only `harness/plan.md`, `harness/tickets/Agent-T89.md`, and `harness/tickets/done/Agent-T89.md`. Confirm no other file changed.
- Run `wc -w` on `harness/roles/orchestrator.md`, `harness/roles/procedures/orchestrator/tool-run.md`, `harness/roles/implementor.md`, and `harness/roles/procedures/implementor/tool-run.md`. Compare the measured values with the recorded targets and with item 3 of [the token-usage backlog](../../token-usage-backlog.md). Confirm that both item 3 rows record the new measured values and the owner decision, record item 3 as done or implemented when all remaining item 3 work is complete, preserve the pre-sizing safety condition, and change no other row or section.
- Review the rule inventory at `harness/runs/<run-id>/rule-inventory.md`. Confirm it accounts for every moved rule or sentence, uses the required columns, quotes or names the exact procedure-table trigger, records `split` with every destination when a baseline line or paragraph mixes triggers, and that every `moved verbatim` claim passes an exact-line comparison. Confirm no inventory row is dropped.
- Confirm that only genuinely conditional rules moved, every rule that applies to every run or to a situation no single trigger covers stays in the core, no shared rule moved to meet a target, every existing obligation is preserved in meaning, and no moved rule is duplicated across independently loaded procedures.
- Confirm that each core's selector table, exact load triggers, and content summaries remain consistent with the changed procedures, that the core and selected procedures agree, and that no loaded procedure depends on unloaded text.
- Walk through scenarios R1 through R11 in the handoff and record each result, naming a concrete example ticket and the exact matching trigger for every loaded procedure in each scenario. Confirm combined and unknown trigger fail-closed behavior is preserved.
- Confirm that no other role contract, wrapper, application file, gate, runner, ticket spec, lesson file, or backlog row or section changed, and that no unrelated ambiguity was resolved.

Required review is manual because the changed behavior is role-contract prose that an agent interprets. The Evaluator independently checks scenarios R1 through R11, the rule inventory, links, formatting, changed paths, measurements, and acceptance criteria.

## One-time manual verification

None that requires a human. The scenario walk-through, rule inventory, link checks, and measurements are agent-performed and Evaluator-checked.

## Acceptance criteria

The Evaluator judges the complete declared scope, not only passing commands.

- `wc -w harness/roles/orchestrator.md` is at most 7,200 words and `harness/roles/orchestrator.md` plus `harness/roles/procedures/orchestrator/tool-run.md` is at most 8,500 words. `wc -w harness/roles/implementor.md` is at most 3,400 words and `harness/roles/implementor.md` plus `harness/roles/procedures/implementor/tool-run.md` is at most 4,000 words. If a target cannot be met without moving a shared rule, the handoff reports the measured count and the exact blocking rules and the run stops for owner refinement; no target is exceeded silently or claimed as met.
- Only genuinely conditional rules moved from each core into existing matching procedures whose exact selector trigger loads in every situation where the rule applies. Every rule that applies to every run or to situations that no single trigger covers stays in the core. No shared rule moved to meet a target, and no new procedure file was created.
- Every existing obligation is preserved in meaning. Reworded or relocated rules keep the same requirement and scope. No new policy was added and no unrelated ambiguity was resolved. Positional references needed after a move are explicit file links.
- Each core's selector table, exact load triggers, content summaries, and relative links are consistent with the changed procedures, the core and selected procedures agree, and no loaded procedure depends on unloaded text.
- The ignored run-folder rule inventory accounts for every moved rule or sentence with its baseline opening words, destination file and heading, disposition, exact procedure-table trigger, and destination load situations. Every `moved verbatim` claim passes exact-line comparison, no row is dropped, and no moved rule is duplicated across independently loaded procedures.
- Item 3 in both `Remaining original recommendations` and `Concrete gaps and safety conditions` in the token-usage backlog records the post-implementation measured values for both roles and the owner decision that the Archiver, Learner, and Lightweight contracts stay unsplit with no split target. Item 3 is recorded as done or implemented when all remaining item 3 work is complete, the pre-sizing safety condition is preserved, and no other backlog row or section changed. If the run stops for owner refinement, the backlog is not updated with unmeasured claims.
- Scenarios R1 through R11 are walked through in the handoff and independently checked by the Evaluator, with a concrete example ticket and the exact matching trigger for every loaded procedure. Combined and unknown trigger fail-closed behavior is preserved.
- The implementation changes only the seven profile paths. At closeout only the ticket move and plan row change. No other role contract, wrapper, application file, gate, runner, ticket spec, lesson file, or backlog row or section changes.
- All changed Markdown is Prettier-formatted, every relative Markdown link in each changed file resolves from its own directory, and `git diff --check` and `git diff --cached --check` pass.
- `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test` pass. Harness-only work requires no backend or frontend builds or tests.
- Behavior and files outside the declared scope are unchanged.

## Optional: Specification changes

None.
