# Agent-T72. Move conditional Orchestrator rules to procedures and apply lesson proposals

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

For a tool-managed full-lane Agent ticket, use this exact execution profile.

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "harness/roles/orchestrator.md",
    "harness/roles/procedures/orchestrator/audit.md",
    "harness/roles/procedures/orchestrator/human-acceptance.md",
    "harness/roles/procedures/orchestrator/tool-run.md",
    "harness/templates/ticket.md",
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
    },
    {
      "cwd": ".",
      "argv": ["node", "--test", "harness/scripts/run-ticket.node-test.mjs"]
    }
  ]
}
```

## Intent

The Agent-T70 Orchestrator split reduced the mandatory core, but later tickets added conditional material back into that core. At authoring, `wc -w harness/roles/orchestrator.md harness/roles/procedures/orchestrator/*.md` measures `harness/roles/orchestrator.md` at 9,218 words and the seven procedure files as `audit.md` 2,073, `blocking-child.md` 894, `gate-exceptions.md` 861, `human-acceptance.md` 2,371, `manual-run.md` 2,116, `recovery.md` 2,136, and `tool-run.md` 295 words.

The core still loads conditional rules on every ordinary ticket run. The `## Compliance audit batches` section contains about 1,200 words of audit-only batch rules, plus generic ticket closeout, merge, and commit-message paragraphs that must stay in the core. The `### Paused tool-managed ticket amendments and human-acceptance SHA gate` section contains about 800 words that apply only to paused tool-managed ticket amendments and explicit human-acceptance SHA checks. The core also contains audit-only sentences inside `### Run records, dispatch, and ledger ownership`.

This ticket moves those conditional rules to their owning procedures and applies three pending lesson proposals. `harness/lessons/lesson-Agent-T70-20261214-1547.md` Proposal 1 clarifies how a tool-managed run that stops on `revise` finishes its run log. Proposal 2 names the lane for an owner-authorized manual recovery of a stopped tool-managed run. `harness/lessons/lesson-Agent-T71-20261215-1018.md` Proposal 1 requires the ticket template to name the harness gate self-tests that read changed harness files. The existing pre-sizing safety condition in `harness/token-usage-backlog.md`, added in commit `c2d855a8783c878a2709660d43b9030d703160a0`, stays in force.

## Scope and contract

- This is a full-lane, tool-managed Agent ticket. Change only the six exact paths in the execution profile. Do not change any other file during implementation.
- Do not change other role contracts or wrappers, application code, product behavior, API contracts, generated files, dependencies, gate or runner behavior, ticket status rules, `harness/README.md`, or unrelated policy. Do not resolve unrelated ambiguities. Do not modify either lesson file, including `harness/lessons/lesson-Agent-T70-20261214-1547.md`.
- Prerequisites: None.

### Move audit-only batch rules to `audit.md`

- Move the paragraphs under `## Compliance audit batches` in `harness/roles/orchestrator.md` that define the audit batch branch lifecycle, batch boundaries, ownership, merge, stop, correction-pass limit, continuation, outcomes, and audit-specific evidence and return details into `harness/roles/procedures/orchestrator/audit.md`. Integrate them with the existing `## Audit runs` content so each rule appears once in `audit.md` and every existing audit obligation is preserved.
- Do not move the generic ticket closeout, merge, commit-message, and trailer-recovery paragraphs that follow the audit-batch paragraphs and sit before the next heading in the core. Those are shared ticket rules and must remain in `harness/roles/orchestrator.md`.
- Identify and move the remaining audit-only sentences in `### Run records, dispatch, and ledger ownership` to `audit.md`. These include audit-specific sentences about the run-log artifact, Metrics, closeout, stopped audits, the Evaluator-dispatch correction limit, verdicts and passes, post-footer checks, and audit return fields.
- Keep the core's machine-readable return block field list, the shared field meanings, and short pointers to `audit.md`. Do not move shared safety, ownership, evidence, or stop rules. Do not duplicate a rule in both files; the core may keep only a short pointer to the audit procedure.
- Update the core's procedure table entry for `audit.md` and every cross-reference or anchor that pointed to the core's `Compliance audit batches` section so links resolve to `procedures/orchestrator/audit.md`. Recheck every pointer, including the top routing paragraph, check resolution, branch scope, stopped-run handling, Evaluator-dispatch rules, and the return-block explanation. Remove the empty conditional heading instead of leaving a duplicate section.
- Rewrite relative links in moved text so they resolve from `harness/roles/procedures/orchestrator/audit.md`. Preserve all audit rules, keep agreement with `harness/checks/Compliance-03.md` topics 12 through 15, and preserve the audit procedure's existing content. Do not edit `harness/checks/Compliance-03.md`.

### Move paused-amendment and human-acceptance SHA gate rules to `human-acceptance.md`

- Move all paragraphs under `### Paused tool-managed ticket amendments and human-acceptance SHA gate` from `harness/roles/orchestrator.md` into `harness/roles/procedures/orchestrator/human-acceptance.md`. Add the paused tool-managed ticket amendment trigger and the human-acceptance SHA gate trigger to the core selector table row for `human-acceptance.md`, including their content summary.
- Update every core reference to those rules so the link points to `human-acceptance.md`. Keep only shared safety pointers and the return-block structure in the core. Remove amendment-only sentences from the core when they have no shared effect.
- Preserve every amendment rule, protected-boundary rule, error case, idempotency rule, approval-format rule, and SHA-gate limit. Rewrite any relative links in moved text so they resolve from `human-acceptance.md`.
- Do not duplicate a moved rule in the core and the procedure. A loaded `human-acceptance.md` must not depend on unloaded text. For a paused tool-managed amendment or SHA gate, the selector loads the core, `tool-run.md`, and `human-acceptance.md`.

### Apply lesson proposals

- Apply `harness/lessons/lesson-Agent-T70-20261214-1547.md` Proposal 1 in `harness/roles/procedures/orchestrator/tool-run.md`. In the `revise` paragraph, after `stop for owner disposition under harness/README.md`, add one sentence that states that the runner has no stop command, so the Orchestrator ends the run log with the stopped-run ending in the core: the `stopped` bullet with its reason, exactly one `## SPEC CHANGE` section, and the final `## Metrics` footer. The sentence must also say that the Orchestrator then reports `Outcome: stopped` and `Ledger: in-progress`, and leaves the runner's `state.json` unchanged. Do not add a runner command or change the core stopped-run rule or the owner-disposition rule in `harness/README.md`.
- Apply `harness/lessons/lesson-Agent-T70-20261214-1547.md` Proposal 2 in `harness/roles/orchestrator.md` and `harness/roles/procedures/orchestrator/tool-run.md`. In the core selector paragraph, replace the parenthetical manual-recovery example with a statement that names the lane: an owner-authorized manual recovery of a stopped tool-managed run, as described in `harness/README.md`, is a manual run for its new run folder; load `manual-run.md` and `recovery.md` for it; and apply `tool-run.md` only to the preserved stopped run, which stays unchanged.
- Make the matching one-clause change in the first paragraph of `harness/roles/procedures/orchestrator/tool-run.md` so the core selector and the procedure agree that `tool-run.md` applies only to the preserved stopped tool-managed run and not to the new manual-recovery run folder. Do not change the recovery rules in `harness/README.md` or the runner.
- Apply `harness/lessons/lesson-Agent-T71-20261215-1018.md` Proposal 1 in `harness/templates/ticket.md`. Under `Standard project checks (retain only those that apply):`, replace the bullet `- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.` with a bullet that still says documentation-only and harness-only changes need no application build or test checks and says to state that explicitly. It must then add that harness changes must run the documented gate self-tests in `harness/README.md` that read the changed files. For a change to `harness/gates/`, `harness/roles/`, `harness/templates/`, agent wrappers, `harness/checks/`, or `harness/plan.md`, the bullet must name `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test`. For a wrapper change, it must also name the wrapper test in `harness/README.md`.
- Keep the other standard check bullets and the rest of the ticket template structure unchanged. Do not change gate behavior, self-test contents, or the existing `harness/README.md` instructions.
- `harness/lessons/lesson-Agent-T70-20261214-1547.md` Proposal 3 is already applied as the pre-sizing safety condition in `harness/token-usage-backlog.md`. Preserve it; do not change its wording or move it.

### Size targets and backlog update

- Follow the pre-sizing safety condition in `harness/token-usage-backlog.md`. Estimate the mandatory core from `wc -w` before setting the target. At authoring, the core is 9,218 words. Removing the two conditional sections leaves about 7,256 words, and moving the audit-only sentences from the core should bring it near 7,000 to 7,100 words before the small selector and pointer updates.
- Set these size targets: `harness/roles/orchestrator.md` has at most 7,200 words, and `harness/roles/orchestrator.md` plus `harness/roles/procedures/orchestrator/tool-run.md` have at most 8,500 words together.
- Do not drop or weaken any rule to meet a target. If a target cannot be met without loss, report the measured count and the exact blocking rules in the handoff and stop for owner refinement. A target met only by moving a shared rule to a procedure is not met.
- After the implementation, measure `wc -w harness/roles/orchestrator.md harness/roles/procedures/orchestrator/*.md`. Update the item 3 row in both `Remaining original recommendations` and `Concrete gaps and safety conditions` in `harness/token-usage-backlog.md` to record the new measured values: the core, each of the seven procedures, the core plus `tool-run.md`, and the total of all eight files. Describe this second cleanup in both rows.
- Keep item 3 `Partial`, and state that only the Orchestrator contract is split and the other roles are not split. Preserve the existing pre-sizing safety condition text in the item 3 row of `Concrete gaps and safety conditions`, the Agent-T70 pilot record and its prior measurements, and all other rows and sections. Do not claim that a target was met by moving a shared rule.

### Rule preservation and review

- Write an ignored run-folder rule inventory at `harness/runs/<run-id>/rule-inventory.md` and reference it from the handoff. Map every moved paragraph and sentence from the core to its destination and the situations that load that destination. Confirm for each moved rule that its destination is loaded in every situation where the rule applies. No moved rule may be dropped or weakened. No rule may be duplicated across independently loaded procedures. Keep the inventory in the ignored run folder, not in an implementation commit.
- Include a manual scenario walk-through in the handoff for the following scenarios. The independent Evaluator checks each scenario against the repository text.
- S1 ordinary tool-managed ticket: the core plus `tool-run.md` only.
- S2 manual ticket: the core plus `manual-run.md`.
- S3 audit: the core plus `audit.md`, with all audit batch rules loaded from `audit.md`.
- S4 paused tool-managed ticket amendment or human-acceptance SHA gate: the core plus `tool-run.md` plus `human-acceptance.md`, with all amendment and SHA-gate rules loaded.
- S5 owner-authorized manual recovery of a stopped tool-managed run: the new run uses the core plus `manual-run.md` plus `recovery.md`, and `tool-run.md` applies only to the preserved stopped run.
- S6 tool-managed `revise` verdict: the core plus `tool-run.md`, and the stopped-run ending sentence is present.
- S7 combined triggers: load the union of all matching procedures; for example, an audit-triggered recovery loads the core plus `audit.md` plus `recovery.md`.
- S8 ambiguous or missing trigger state, or a missing procedure file: fail closed and stop or request owner disposition.
- S9 ticket template wording: the harness gate self-test requirement is present in the correct standard check bullet, and the other bullets and template structure are unchanged.

### Lesson provenance

- `harness/lessons/lesson-Agent-T70-20261214-1547.md`, Proposal 1: pending; not applied.
- `harness/lessons/lesson-Agent-T70-20261214-1547.md`, Proposal 2: pending; not applied.
- `harness/lessons/lesson-Agent-T71-20261215-1018.md`, Proposal 1: pending; not applied.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T72.md`
- `harness/tickets/done/Agent-T72.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/roles/orchestrator.md`
- `harness/roles/procedures/orchestrator/audit.md`
- `harness/roles/procedures/orchestrator/human-acceptance.md`
- `harness/roles/procedures/orchestrator/tool-run.md`
- `harness/templates/ticket.md`
- `harness/token-usage-backlog.md`

All six paths are already supported exact declarations in the current commit-scope gate. No ticket-assigned gate extension is needed.

## Mechanical checks

For full execution, the Implementor runs these checks and the independent Evaluator reruns them. The profile checks add to the runner's automatic checks. They do not replace the required reviews or acceptance criteria.

Durable automated tests:

- None new. No executable selector or new harness behavior is added. The existing gate and runner test suites must pass and must not require source changes.

Required commands, all from the repository root:

- `java harness/gates/commit-scope.java --self-test`: exits 0.
- `java harness/gates/preflight.java --self-test`: exits 0, including the `dispatch-guidance` scenario.
- `node --test harness/scripts/run-ticket.node-test.mjs`: the complete suite passes, not a filtered subset.
- Harness-only change: no backend or frontend application builds or tests are required; state that explicitly.
- Confirm `frontend/node_modules/.bin/prettier` is available. Run `make -o install format-markdown FILES="<exact repo-relative Markdown paths changed in the commit>"`, review the exact changed-file list, and run `git diff --check` and `git diff --cached --check`.
- Check that every relative Markdown link in each changed Markdown file resolves from that file's directory. Record the result.
- Run `git diff --name-only <baseline>..<implementation>` and confirm it contains only the six profile paths. At closeout, the ticket move and ledger update add only `harness/plan.md`, `harness/tickets/Agent-T72.md`, and `harness/tickets/done/Agent-T72.md`. Confirm no other file changed.
- Run `wc -w harness/roles/orchestrator.md harness/roles/procedures/orchestrator/*.md` and record the core, each procedure, the core plus `tool-run.md`, and the total of all eight files in the handoff. The Evaluator reruns the measurement.
- Run the rule-inventory comparison against the pre-change text. Confirm every moved paragraph and sentence has a destination, is loaded in every applicable situation, is neither dropped nor weakened, and is not duplicated across independently loaded procedures. Confirm the generic ticket closeout, merge, commit-message, and trailer-recovery paragraphs remain in the core.
- Verify the moved audit batch rules agree with `harness/checks/Compliance-03.md` topics 12 through 15, and confirm `harness/checks/Compliance-03.md` itself is unchanged.
- Verify the template change keeps all other standard check bullets and the ticket template structure unchanged, and that no gate, self-test, runner, or `harness/README.md` file changed.

Required review (manual; not automatable because procedure selection is prose that an agent interprets, and no executable selector exists). The Implementor records the rule inventory and scenario walk-through in the handoff and the ignored run folder. The Evaluator independently checks the rule inventory, each scenario S1 through S9, link resolution, formatting, changed paths, and measurements.

## One-time manual verification

None that requires a human. The scenario trace, rule inventory, link checks, and measurements are agent-performed and Evaluator-checked.

## Acceptance criteria

The Evaluator judges the complete declared scope, not only passing commands.

- The audit batch paragraphs from the core are integrated into `harness/roles/procedures/orchestrator/audit.md`, and audit-only sentences from `### Run records, dispatch, and ledger ownership` moved there. Every audit rule is preserved and loaded on an audit, no rule is duplicated in the core, and the generic ticket closeout, merge, commit-message, and trailer-recovery paragraphs remain in the core. Every core cross-reference that pointed to `Compliance audit batches` resolves to `procedures/orchestrator/audit.md`. The core keeps the machine-readable return block field list, shared field meanings, and short pointers. `harness/checks/Compliance-03.md` topics 12 through 15 still agree with the moved and retained rules, and that check file is unchanged (S3, rule inventory).
- The paused tool-managed amendment and human-acceptance SHA gate rules are moved to `human-acceptance.md`. The core selector table row for `human-acceptance.md` names both triggers, core references point to the procedure, and only shared safety pointers and the return-block structure remain. Every amendment rule, protected-boundary rule, error case, idempotency rule, approval-format rule, and SHA-gate limit is preserved, with no duplicated rule in the core (S4, rule inventory).
- `harness/roles/procedures/orchestrator/tool-run.md` contains the required stopped-run ending sentence after `stop for owner disposition under harness/README.md`. It states the runner has no stop command, the Orchestrator writes the `stopped` bullet with its reason, exactly one `## SPEC CHANGE` section, and the final `## Metrics` footer, reports `Outcome: stopped` and `Ledger: in-progress`, and leaves `state.json` unchanged. No runner command, core stopped-run rule, or `harness/README.md` owner-disposition rule changes (S6).
- The core selector paragraph states that an owner-authorized manual recovery of a stopped tool-managed run is a manual run for its new run folder, loads `manual-run.md` and `recovery.md` for it, and applies `tool-run.md` only to the preserved stopped run. The first paragraph of `tool-run.md` has the matching clause. The recovery rules in `harness/README.md` and the runner are unchanged (S5).
- `harness/templates/ticket.md` replaces only the documentation-only or harness-only checks bullet as specified. The replacement still says no application build or test checks are required, requires the documented harness gate self-tests for the named harness paths, names `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test`, and names the wrapper test for a wrapper change. All other standard check bullets and the template structure are unchanged, and no gate behavior, self-test content, or `harness/README.md` instruction changes (S9).
- The rule inventory accounts for every moved paragraph and sentence with its destination and applicable loads. No moved rule is dropped, weakened, or duplicated across independently loaded procedures, and the generic ticket closeout, merge, commit-message, and trailer-recovery paragraphs remain in the core. The scenario walk-through covers S1 through S9, loads the union for combined triggers, and fails closed on ambiguous or missing triggers (S1–S9).
- Measured with `wc -w`, `harness/roles/orchestrator.md` has at most 7,200 words, and the core plus `tool-run.md` has at most 8,500 words. If a target cannot be met without rule loss, the handoff reports the measured count and exact blocking rules and the run stops for owner refinement; the target is not claimed as met. No target is met by moving a shared rule to a procedure.
- Both item 3 rows in `harness/token-usage-backlog.md` record the new measured core, each procedure, core plus `tool-run.md`, and total of all eight files, and describe this second cleanup. Item 3 stays `Partial`, states that only the Orchestrator contract is split and the other roles are not split, and preserves the pre-sizing safety condition text, the Agent-T70 pilot record and prior measurements, and all other rows and sections.
- `java harness/gates/commit-scope.java --self-test`, `java harness/gates/preflight.java --self-test`, and the complete `node --test harness/scripts/run-ticket.node-test.mjs` suite pass. Changed Markdown is Prettier-formatted, relative links resolve, and `git diff --check` passes. The implementation changes only the six profile paths; only the ticket move and plan row change at closeout. No other role contract or wrapper, application code, product behavior, API contract, generated file, dependency, gate or runner behavior, ticket status rule, `harness/README.md`, lesson file, or unrelated policy changes. Behavior outside the declared scope remains unchanged.
- The three lesson provenance associations stay `pending; not applied` in this ticket, and no lesson file is edited. Record an association as applied only after an independent Evaluator pass and current owning-document verification through the normal authorized lesson-status process. Failed, stopped, awaiting-human, partial, ambiguous, or unverified work stays pending or tracked, and retries are idempotent.

## Optional: Specification changes

None.
