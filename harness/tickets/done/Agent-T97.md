# Agent-T97. Clarify split-ticket sizing and diagram-change acceptance rules

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

For a tool-managed full-lane Agent ticket, use this exact execution profile.

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "harness/roles/procedures/ticket-author/acceptance-and-verification.md",
    "harness/roles/procedures/ticket-author/specialized-harness-and-process.md"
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

Five pending lesson proposals describe gaps in two conditional procedures of the already-split Ticket Author contract. `harness/lessons/lesson-Agent-T89-20261221-0839.md` Proposal 1 adds a single-trigger check before naming split-ticket candidate clauses. `harness/lessons/lesson-Agent-T89-20261221-0839.md` Proposal 2 bases split-ticket core word targets on the post-trigger retained-core bound. `harness/lessons/lesson-Agent-T91-20261221-1002.md` Proposal 1 adds a word-target check when a ticket changes an already split role contract. `harness/lessons/lesson-Dev-T41-20261220-2318.md` Proposal 2 requires exact diagram or table change elements when other elements must stay unchanged. `harness/lessons/lesson-Dev-T44-20261220-2224.md` Proposal 2 keeps Orchestrator closeout mechanics out of Evaluator acceptance criteria.

This ticket applies all five proposals in `harness/roles/procedures/ticket-author/specialized-harness-and-process.md` and `harness/roles/procedures/ticket-author/acceptance-and-verification.md`. The Ticket Author contract is already split into the mandatory core `harness/roles/ticket-author.md` and seven conditional procedures under `harness/roles/procedures/ticket-author/`. This ticket changes no role core. The current `wc -w` authoring baseline is 1,973 words for `harness/roles/ticket-author.md`, 1,085 words for `harness/roles/procedures/ticket-author/specialized-harness-and-process.md`, and 1,828 words for `harness/roles/procedures/ticket-author/acceptance-and-verification.md`. Item 3 of [the token-usage backlog](../../token-usage-backlog.md) records 1,970 words for the Ticket Author core against a target of 3,200 words. The procedures are outside that recorded role-core target and have no recorded word target. The core is far below its target.

Affected roles and surfaces: the two selected Ticket Author procedure paths named in the execution profile. The Ticket Author core, the other five Ticket Author procedures, other role contracts and procedures, `harness/token-usage-backlog.md`, the runner, gates, wrappers, checks, templates, lesson files, application code, API contracts, generated files, dependencies, and other tickets remain unchanged. The core and the two selected procedures must agree. No report source exists for this ticket.

## Scope and contract

- This is a full-lane, tool-managed Agent ticket with `changeClass: standard`. Change only the two exact implementation paths in the execution profile. Do not change any other file during implementation. Do not create a new role, procedure, template, script, or test file. Do not add a dependency, network service, watcher, or launcher. Do not change backend or frontend application behavior, API contracts, generated contracts or types, or other tickets.
- Complete the already-split contract rule: the Ticket Author contract is already split into the mandatory core `harness/roles/ticket-author.md` and seven conditional procedures. The two selected Ticket Author procedure paths whose rules this ticket changes are `harness/roles/procedures/ticket-author/specialized-harness-and-process.md`, whose exact selector trigger is "Role-contract split tickets, tickets that change an already split role contract, ticket-own-index or workflow changes, follow-up transient-status wording, tracked learnings edit restrictions, formatter or verbatim-region requirements, reusable mechanism or durable-test checks, optional validator definitions, and other harness or process-specific patterns.", and `harness/roles/procedures/ticket-author/acceptance-and-verification.md`, whose exact selector trigger is "Writing or reviewing acceptance criteria, mechanical checks, project checks, one-time manual verification, check install or dependency recipes, documentation-only test proof, explicit prohibitions or scope boundaries, developer-tooling guidance, inter-agent dispatch changes, URL or host validation policy questions, safeguard parity for new editing paths, or policy or decision clarification for acceptance." List both selected procedure paths under `Scope-gate allowances` and in `Execution profile.paths`. No other selected Ticket Author procedure path changes. The Ticket Author core and these two selected procedures must agree: the core governs, and the selected procedures add only the bounded details defined in this ticket without conflicting with, weakening, or overriding the core. No selector trigger or content summary change is required; if a change becomes necessary, stop for owner refinement rather than editing the selector table.
- Word-target boundary: the Ticket Author core `harness/roles/ticket-author.md` is not edited by this ticket. Item 3 of `harness/token-usage-backlog.md` records the Ticket Author core as 1,970 words against a target of 3,200 words. Conditional procedures are not included in that recorded role-core target and have no recorded word target. Require that no role-core word target is exceeded after implementation. The core must remain at most 3,200 words and keep its authoring count of 1,973 words, the other role cores must remain unchanged, and the recorded target values and item 3 measurements must remain unchanged. Do not edit `harness/token-usage-backlog.md` or change any recorded target.
- Scope-gate classification: both exact implementation paths are exact declarable paths in the current `harness/gates/commit-scope.java`, not built-in paths. List both under `Additional implementation paths` and in `Execution profile.paths`. No gate change, new declarable path, or ticket-assigned gate extension is requested. Do not edit the gate, allowances input, or scope rules.
- Preserve every existing rule, constraint, link, paragraph boundary, and ownership boundary outside the requested additions. Do not weaken or duplicate rules, add new policy, or edit lesson files. Keep the existing rule-inventory, exact-trigger, review-scenario, pre-sizing, no-new-template, selector-table, selected-procedure, scope-allowance, split-ticket size-record, pre-sizing safety condition, and current target-value rules unchanged as specified below.

### Single-trigger check before naming split-ticket candidate clauses

In `harness/roles/procedures/ticket-author/specialized-harness-and-process.md`, in the paragraph beginning ``For tickets that split a role contract into a core and conditional procedures, require the ticket's rule-inventory instruction to record where each sentence or obligation applies when a baseline line mixes rules with different triggers, and to require a `split` entry for that line.``, add one requirement inside that existing paragraph. It must state that the Ticket Author checks each named candidate clause against the exact trigger of its named destination procedure for every situation where the clause applies, including pre-dispatch checks and each stop, pause, failure, recovery, and closeout branch, before naming it as a candidate. When any such situation falls outside the trigger, the ticket must not name the clause as a candidate or offer alternative destinations for it, and must list it as kept in the core instead. Keep the existing rule-inventory, exact-trigger, review-scenario, pre-sizing, and no-new-template rules unchanged.

### Post-trigger retained-core bound for split-ticket word targets

In the same file, in the sentence beginning ``For a split ticket that sets a core word target, require the ticket's size section to be a completed record with the measured authoring baseline from `wc -w`, the baseline rule groups that stay in the core and their measured or explicitly bounded word count, and the resulting target.``, require the recorded retained-core bound to include every clause that fails the single-trigger test defined above and to be at or below the target. When the bound exceeds the target, require the ticket either to set the target from that bound or, when an existing target is kept, to state in the acceptance criteria that tightening must keep each branch-specific prohibition's own qualifier and object wording and must not merge separately scoped branches into one shared sentence, and to require a fresh measurement after each wording change. Keep the existing pre-sizing safety condition in `harness/token-usage-backlog.md`, the current target values, and the no-new-template rule unchanged.

### Word-target check when changing an already split role contract

In `harness/roles/procedures/ticket-author/specialized-harness-and-process.md`, in the `## Changing an already split role contract` section, in the paragraph beginning ``When authoring or refining a ticket that changes a role contract that is already split into a core and conditional procedures, read the current core selector table and list every selected procedure path whose rules the ticket changes under `Scope-gate allowances`, and under `Execution profile.paths` when a profile exists.``, add one requirement inside that paragraph. It must require the Ticket Author to measure the affected core and core-plus-`tool-run.md` counts with `wc -w` against the targets recorded in item 3 of `harness/token-usage-backlog.md` before finalizing a ticket whose additions change those files. When the planned additions would push a count above its recorded target, the ticket must either include the meaning-preserving tightening and the item 3 measurement update path in its scope, or state an owner-approved target change and record the new measurements in item 3, instead of leaving a stale measurement and a separate restoration ticket. Keep the existing selector-table, selected-procedure, scope-allowance, split-ticket size-record, and no-new-template rules unchanged, and do not change the recorded targets in this edit.

### Tracked-learning closeout acceptance criteria

In `harness/roles/procedures/ticket-author/specialized-harness-and-process.md`, in the paragraph beginning ``Do not assign Implementors edits to tracked files under `learnings/`.``, after the sentence `If the ticket explicitly requires a tracked learning update, name its exact path as Orchestrator-closeout-only, separate from implementation paths and profile paths.`, add the acceptance-criteria rule for a ticket that explicitly requires a tracked learning update. Acceptance criteria for such a ticket describe the applied working-tree edit, its recorded checks, and the unchanged surrounding content, and do not require the later Orchestrator closeout commit, ticket move, or plan-row closeout, because the independent Evaluator runs before those steps. State that the no-implementation-paths declaration and closeout-commit scope belong in Scope and contract, Mechanical checks, or the closeout-only allowance text instead. Keep the rule that only the Orchestrator persists tracked learning updates and the rule that such paths stay separate from implementation and profile paths unchanged.

### Exact diagram or table change elements

In `harness/roles/procedures/ticket-author/acceptance-and-verification.md`, add one new paragraph at the end of the `## Acceptance and verification` section, immediately after the paragraph beginning `The Ticket Author may use the [check recommendation report](../../../README.md#check-recommendation-report) as advisory input when selecting or reviewing mechanical checks.` The new rule applies to a ticket that changes a diagram or table and also says other nodes, labels, rows, or edges stay unchanged. It says to list the exact elements that may change in Scope and contract, the matching review check, and the acceptance criteria with the same wording, and to check before finalizing that no preservation clause covers an element that another required change must modify. Keep this limited to named diagram or table changes; do not change general preservation wording for files or sections.

### Lesson provenance

- `harness/lessons/lesson-Agent-T89-20261221-0839.md`, Proposal 1: pending; not applied.
- `harness/lessons/lesson-Agent-T89-20261221-0839.md`, Proposal 2: pending; not applied.
- `harness/lessons/lesson-Agent-T91-20261221-1002.md`, Proposal 1: pending; not applied.
- `harness/lessons/lesson-Dev-T41-20261220-2318.md`, Proposal 2: pending; not applied.
- `harness/lessons/lesson-Dev-T44-20261220-2224.md`, Proposal 2: pending; not applied.

These five proposals are the only lesson sources for this ticket. Other proposals in those lesson files are out of scope. No lesson file is edited or marked applied during implementation.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T97.md`
- `harness/tickets/done/Agent-T97.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/roles/procedures/ticket-author/acceptance-and-verification.md`
- `harness/roles/procedures/ticket-author/specialized-harness-and-process.md`

Both paths are exact declarable paths in the current `harness/gates/commit-scope.java`. Neither is built in. Each path is listed in `Execution profile.paths` and here. These are the only selected Ticket Author procedure paths whose rules this ticket changes. No other procedure path changes. No ticket-assigned gate extension is requested.

## Mechanical checks

For full execution, the Implementor runs these checks and the independent Evaluator reruns them. The profile checks add to the runner's automatic checks. They do not replace the acceptance criteria.

Durable automated tests:

- None; this ticket changes role-procedure prose only and adds no executable behavior. No durable automated test asserts the new wording; a wording test would duplicate contract text without testing real runs. The Evaluator verifies the requirements by source inspection. Automation is inappropriate for this wording-only scope.
- Existing `java harness/gates/commit-scope.java --self-test` validates the exact declarable implementation paths and existing gate behavior; no gate change is requested.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no application build or test checks are required; state that explicitly. Do not run backend or frontend application build or test commands for this ticket.
- Because the change touches `harness/roles/`, run from the repository root `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test`; both must exit 0.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure, including paragraph boundaries at the named paragraphs.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="harness/roles/procedures/ticket-author/acceptance-and-verification.md harness/roles/procedures/ticket-author/specialized-harness-and-process.md"` from the repository root, review the exact changed-file list, and run `git diff --check`.
- Word-target boundary check: run `wc -w` on `harness/roles/ticket-author.md`, `harness/roles/procedures/ticket-author/acceptance-and-verification.md`, and `harness/roles/procedures/ticket-author/specialized-harness-and-process.md`. Confirm the core count is unchanged at 1,973 words and at most 3,200 words, report the procedure counts without claiming a recorded target for them, confirm item 3 target values and measurements in `harness/token-usage-backlog.md` are unchanged, and confirm no role-core word target is exceeded.
- Text review: inspect the edited paragraphs in both files against every requirement in this ticket. Confirm the two `Agent-T89` requirements are inside the paragraph beginning `For tickets that split a role contract into a core and conditional procedures, require the ticket's rule-inventory instruction`; the `Agent-T91` requirement is inside the `## Changing an already split role contract` paragraph beginning `When authoring or refining a ticket that changes a role contract that is already split into a core and conditional procedures, read the current core selector table`; the `Dev-T44` requirement follows the named sentence in the paragraph beginning ``Do not assign Implementors edits to tracked files under `learnings/`.``; and the `Dev-T41` rule is a new paragraph in the `## Acceptance and verification` section after the paragraph beginning `The Ticket Author may use the [check recommendation report](../../../README.md#check-recommendation-report) as advisory input when selecting or reviewing mechanical checks.` Confirm all proposal details and limits are present, the core and both selected procedures agree, the preserved rules are unchanged, and `Dev-T44` Proposal 2 does not require closeout mechanics in acceptance criteria.
- Scope-gate classification check: confirm `harness/roles/procedures/ticket-author/acceptance-and-verification.md` and `harness/roles/procedures/ticket-author/specialized-harness-and-process.md` are exact declarable paths in the current `harness/gates/commit-scope.java` and neither is built in. Confirm no gate, allowance input, or scope source changes.
- Changed-path review: run `git diff --name-only <baseline>..<implementation>` and confirm it contains only `harness/roles/procedures/ticket-author/acceptance-and-verification.md` and `harness/roles/procedures/ticket-author/specialized-harness-and-process.md`. At closeout, the ticket move and ledger update add only `harness/plan.md`, `harness/tickets/Agent-T97.md`, and `harness/tickets/done/Agent-T97.md`, plus standard verified learning-topic files when present. Confirm no other file changed.

## One-time manual verification

None. The Implementor and Evaluator verify the procedure changes by source review and the named checks. No human-only check applies.

## Acceptance criteria

- The `Agent-T89` Proposal 1 requirement is in the paragraph beginning ``For tickets that split a role contract into a core and conditional procedures, require the ticket's rule-inventory instruction to record where each sentence or obligation applies when a baseline line mixes rules with different triggers, and to require a `split` entry for that line.`` of `harness/roles/procedures/ticket-author/specialized-harness-and-process.md`: the Ticket Author checks each named candidate clause against the exact trigger of its named destination procedure for every situation where the clause applies, including pre-dispatch checks and each stop, pause, failure, recovery, and closeout branch, before naming it as a candidate; when any such situation falls outside the trigger, the ticket must not name the clause as a candidate or offer alternative destinations for it, and must list it as kept in the core instead. The existing rule-inventory, exact-trigger, review-scenario, pre-sizing, and no-new-template rules are unchanged.
- The `Agent-T89` Proposal 2 requirement extends the sentence beginning ``For a split ticket that sets a core word target, require the ticket's size section to be a completed record with the measured authoring baseline from `wc -w`, the baseline rule groups that stay in the core and their measured or explicitly bounded word count, and the resulting target.``: the recorded retained-core bound includes every clause that fails the single-trigger test and is at or below the target; when the bound exceeds the target, the ticket either sets the target from that bound or, when an existing target is kept, states in the acceptance criteria that tightening must keep each branch-specific prohibition's own qualifier and object wording and must not merge separately scoped branches into one shared sentence, and requires a fresh measurement after each wording change. The pre-sizing safety condition in `harness/token-usage-backlog.md`, the current target values, and the no-new-template rule are unchanged.
- The `Agent-T91` Proposal 1 requirement is in the `## Changing an already split role contract` section paragraph beginning ``When authoring or refining a ticket that changes a role contract that is already split into a core and conditional procedures, read the current core selector table and list every selected procedure path whose rules the ticket changes under `Scope-gate allowances`, and under `Execution profile.paths` when a profile exists.``: the Ticket Author measures the affected core and core-plus-`tool-run.md` counts with `wc -w` against the targets recorded in item 3 of `harness/token-usage-backlog.md` before finalizing a ticket whose additions change those files; when the planned additions would push a count above its recorded target, the ticket either includes the meaning-preserving tightening and the item 3 measurement update path in its scope, or states an owner-approved target change and records the new measurements in item 3, instead of leaving a stale measurement and a separate restoration ticket. The existing selector-table, selected-procedure, scope-allowance, split-ticket size-record, and no-new-template rules are unchanged, and the recorded targets are unchanged.
- The `Dev-T44` Proposal 2 requirement is in the paragraph beginning ``Do not assign Implementors edits to tracked files under `learnings/`.`` after the sentence naming the exact path as Orchestrator-closeout-only: acceptance criteria for a ticket that explicitly requires a tracked learning update describe the applied working-tree edit, its recorded checks, and the unchanged surrounding content, and do not require the later Orchestrator closeout commit, ticket move, or plan-row closeout, because the independent Evaluator runs before those steps; the no-implementation-paths declaration and closeout-commit scope belong in Scope and contract, Mechanical checks, or the closeout-only allowance text instead. The rule that only the Orchestrator persists tracked learning updates and the rule that such paths stay separate from implementation and profile paths are unchanged.
- The `Dev-T41` Proposal 2 rule is a new paragraph in the `## Acceptance and verification` section of `harness/roles/procedures/ticket-author/acceptance-and-verification.md` after the paragraph beginning `The Ticket Author may use the [check recommendation report](../../../README.md#check-recommendation-report) as advisory input when selecting or reviewing mechanical checks.`: for a ticket that changes a diagram or table and also says other nodes, labels, rows, or edges stay unchanged, it lists the exact elements that may change in Scope and contract, the matching review check, and the acceptance criteria with the same wording, and checks before finalizing that no preservation clause covers an element that another required change must modify. It is limited to named diagram or table changes, and general preservation wording for files or sections is unchanged.
- The Ticket Author core and both selected procedures agree. Only `harness/roles/procedures/ticket-author/specialized-harness-and-process.md` and `harness/roles/procedures/ticket-author/acceptance-and-verification.md` change during implementation; no selector trigger or summary changes. The Ticket Author core, the other five Ticket Author procedures, other role contracts and procedures, `harness/token-usage-backlog.md`, the runner, gates, wrappers, checks, templates, lesson files, application code, API contracts, generated files, dependencies, and other tickets are unchanged. Other proposals in the source lessons are not implemented.
- No role-core word target is exceeded. `wc -w harness/roles/ticket-author.md` is unchanged at 1,973 words and at most 3,200 words, the other role cores are unchanged, the procedure counts are reported but are outside the recorded role-core target, and item 3 target values and measurements in `harness/token-usage-backlog.md` are unchanged.
- Scope-gate classification is confirmed: both implementation paths are exact declarable paths in `harness/gates/commit-scope.java`, neither is built in, both appear in `Execution profile.paths` and under `Additional implementation paths`, and no gate, allowance input, or scope source changes.
- Only the two execution profile paths change during implementation. At closeout, the ticket move and ledger update add only `harness/plan.md`, `harness/tickets/Agent-T97.md`, and `harness/tickets/done/Agent-T97.md`, plus standard verified learning-topic files when present.
- Both gate self-tests exit 0, Prettier formatting leaves the exact two implementation files, `git diff --check` reports no errors, the documentation-only checks require no application build or test, the word-target boundary check passes, the named paragraph boundaries are verified, and changed-path review matches.
- For lesson-provenance work, each exact association is reconciled only after an independent passing evaluation and current owning-document verification. Verify both ticket and owning-document links resolve, preserve tracked or unresolved status for failed, stopped, awaiting-human, partial, ambiguous, or unverified work, and make retries idempotent. The Orchestrator records any follow-up ticket link or verified owning-document evidence and disposition; the Implementor does not edit lesson files or mark proposals applied.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
