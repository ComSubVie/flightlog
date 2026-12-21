# Agent-T94. Document manual-run status and learning-topic closeout procedures

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

For a tool-managed full-lane Agent ticket, use this exact execution profile.

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "harness/roles/orchestrator.md",
    "harness/roles/procedures/orchestrator/manual-run.md",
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

Two pending lesson proposals describe gaps in the Orchestrator manual full-lane procedure. `Dev-T43` Proposal 1 records a duplicate ledger transition bullet: the Orchestrator wrote its own ledger bullet, and the `manual-status` helper then appended its own ledger bullet. `Dev-T44` Proposal 1 records a ticket with no implementation paths whose only deliverable is a ticket-declared Orchestrator-closeout-only `learnings/<topic>.md` path: the Orchestrator applied the edit before dispatch, and the Implementor made a no-op pass.

This ticket applies both proposals to `harness/roles/procedures/orchestrator/manual-run.md` and the matching core exception to `harness/roles/orchestrator.md`. It also requires the implemented change to keep the Orchestrator core within its recorded word target and to update the matching measurement record in `harness/token-usage-backlog.md`.

Current `wc -w` authoring baseline on HEAD: `harness/roles/orchestrator.md` 7,192 words and `harness/roles/procedures/orchestrator/tool-run.md` 1,201 words, so the core plus `tool-run.md` is 8,393 words. The recorded targets in item 3 of [the token-usage backlog](../../token-usage-backlog.md) are 7,200 words for the Orchestrator core and 8,500 words for core plus `tool-run.md`. This ticket adds core text, so it requires meaning-preserving tightening to stay within those targets. The added text in `manual-run.md` does not count toward either recorded target.

Affected roles and surfaces: the full-lane Orchestrator core `harness/roles/orchestrator.md`, the selected `harness/roles/procedures/orchestrator/manual-run.md` procedure, and item 3 of `harness/token-usage-backlog.md`. `harness/README.md` is reviewed as the unchanged command reference for the manual helpers. Other procedures, the runner, gates, wrappers, checks, templates, the lightweight contract, application code, API contracts, generated files, dependencies, and other tickets remain unchanged. `Dev-T44` Proposal 2 is excluded and is already implemented by [Agent-T97](../done/Agent-T97.md). No report source exists for this ticket.

## Scope and contract

- This is a full-lane, tool-managed Agent ticket with `changeClass: standard`. Change only the three exact implementation paths in the execution profile. Do not change any other file during implementation. Do not create a new role, procedure, script, template, or test file. Do not add a dependency, network service, watcher, or launcher. Do not change backend or frontend application behavior, API contracts, generated contracts or types, or other tickets.
- Complete the already-split contract rule: the Orchestrator contract is already split into the mandatory core `harness/roles/orchestrator.md` and selected conditional procedures. The only selected Orchestrator procedure path whose rules this ticket changes is `harness/roles/procedures/orchestrator/manual-run.md`, whose exact selector trigger is "The ticket has no execution profile, or the run is an owner-authorized manual recovery of a stopped tool-managed run whose ticket keeps an execution profile." List that selected procedure path under `Scope-gate allowances` and in `Execution profile.paths`. No other selected procedure path changes. The Orchestrator core and the selected `manual-run.md` procedure must agree: the core's technical-learnings, scope, and ownership rules govern, and `manual-run.md` adds only the bounded manual full-lane details and exceptions defined in this ticket without conflicting with, weakening, or overriding the core. No selector trigger or content summary change is required; if a change becomes necessary, stop for owner refinement rather than editing the selector table.
- Scope-gate classification: all three exact implementation paths are exact declarable paths in the current `harness/gates/commit-scope.java`, not built-in paths. List all three under `Additional implementation paths` and in the execution profile. No gate change, new declarable path, or ticket-assigned gate extension is requested. Do not edit the gate, allowances input, or scope rules.
- Preserve every existing rule, constraint, link, bullet form, timestamp rule, gate exit-code rule, pass-chain rule, approval rule, closeout rule, learning-topic rule, and ownership boundary outside the requested additions. Do not weaken or duplicate rules, add new policy, or edit lesson files. Preserve `harness/README.md`, including its `Manual workflow bookkeeping` section and its `manual-status` command reference, unchanged. Keep the `manual-status` helper behavior, the transition-authorization rule, the scope gate, the separation between implementation and closeout allowances, and the rule that Implementors and Evaluators do not edit tracked learnings unchanged.

### Manual-status helper ledger bullet and run order

In `harness/roles/procedures/orchestrator/manual-run.md`, apply `Dev-T43` Proposal 1 in the paragraph beginning `For an established manual run, use the bounded [manual bookkeeping helpers](../../../README.md#manual-workflow-bookkeeping) when their checks apply to record current-time events, create and scope-check a pass manifest, and change an existing ticket's non-done lifecycle status.` Add all of these details:

- `manual-status` appends one current-time `ledger <ticket-id>: <previous> -> <next>; Done on remains empty` bullet to `run.log` and updates the heartbeat.
- Run `manual-status` after the readiness and decision checks and before appending the `Implementor dispatched pass N` bullet.
- Do not write a separate ledger bullet for that transition when the helper writes it.
- Keep the existing transition-authorization rule, the helpers' behavior, and the README command reference otherwise unchanged.

### Manual full-lane sequence for a declared learning-topic closeout deliverable

In `harness/roles/procedures/orchestrator/manual-run.md`, apply `Dev-T44` Proposal 1 by adding a short paragraph in the manual bookkeeping section immediately after the paragraph beginning `For an established manual run, use the bounded [manual bookkeeping helpers](../../../README.md#manual-workflow-bookkeeping) when their checks apply to record current-time events, create and scope-check a pass manifest, and change an existing ticket's non-done lifecycle status.` and before `## Run token-usage metadata for a manual full-lane run`. This paragraph applies only to a ticket with no implementation paths whose only deliverable is a ticket-declared Orchestrator-closeout-only `learnings/<topic>.md` path. State all of these details:

- After scope readiness and the decision gate, the Orchestrator applies the exact ticket edit in the working tree, formats it, runs the ticket checks, and records those checks.
- The Orchestrator dispatches Implementor pass 1 for the no-op/resolved verification handoff with an empty `changed-paths-1.txt`.
- The Orchestrator gives the Evaluator the captured baseline-to-working-tree diff of that exact `learnings/<topic>.md` path as the candidate change.
- After a pass, the Orchestrator includes that declared path in the closeout commit.
- Keep the scope gate, the separation between implementation and closeout allowances, and the rule that Implementors and Evaluators do not edit tracked learnings unchanged. This sequence adds no permission for any other tracked learning edit or implementation path.

In `harness/roles/orchestrator.md`, add a matching exception sentence to the Technical learnings rule in the paragraph beginning `Follow [technical learning capture](../../learnings/README.md) for every ticket and audit run.` Qualify the sentence `Do not edit tracked learnings during the implementation/evaluation loop or blocking-child checkpoint; retain candidates in existing run artifacts until closeout, keeping branch-switch and clean-tree rules unchanged.` so the ban names run-discovered learning candidates and does not cover a ticket-declared Orchestrator-closeout-only `learnings/<topic>.md` deliverable for a ticket with no implementation paths. Keep the scope gate, the separation between implementation and closeout allowances, the narrow learning-content exception, and the rule that Implementors and Evaluators do not edit tracked learnings unchanged.

### Size targets, tightening, and backlog measurement update

- Keep the recorded targets unchanged without owner approval: `harness/roles/orchestrator.md` has at most 7,200 words, and `harness/roles/orchestrator.md` plus `harness/roles/procedures/orchestrator/tool-run.md` has at most 8,500 words together. Do not change these target values in the backlog or anywhere else.
- Authoring baseline measured with `wc -w` on HEAD: `harness/roles/orchestrator.md` 7,192 words, `harness/roles/procedures/orchestrator/tool-run.md` 1,201 words, core plus `tool-run.md` 8,393 words. Item 3 of `harness/token-usage-backlog.md` currently records 7,192 and 8,393.
- Add the requirements above concisely and without duplicating rules across the core and `manual-run.md`, and apply meaning-preserving tightening to the Orchestrator core sufficient to keep the core at or below 7,200 words and core plus `tool-run.md` at or below 8,500 words after all additions. Tightening must preserve every existing and new obligation in meaning. Do not drop or weaken any rule, and do not meet a target by moving a shared rule to a procedure.
- If a target cannot be met without dropping an obligation or moving a shared rule, report the measured count and the exact blocking rules in the handoff and stop for owner refinement. Do not exceed a target silently and do not claim that a target is met. The backlog then records the stop result instead of a false claim.
- After implementation and fresh `wc -w` measurements, update item 3 in both `Remaining original recommendations` and `Concrete gaps and safety conditions` in `harness/token-usage-backlog.md` with the post-implementation measured Orchestrator core and core-plus-`tool-run.md` values. This is an explicitly declared owning-file implementation update, not a closeout-only edit: perform it in implementation after the final measurements so the recorded values match the final implementation. Keep the Evaluator and Implementor measurements, the owner decision that the Archiver, Learner, and Lightweight contracts stay unsplit, the pre-sizing safety condition, the target values, and all other rows and sections unchanged.
- Keep item 3 status `Implemented` when both target checks are met and the measurements are updated. If the run stops for owner refinement, record the measured counts and the exact blocking rules as the stop result, not a false claim that a target is met.

### Preservation and review scenarios

Require the Implementor handoff and the Evaluator verdict to walk through each scenario below. Use the concrete example runs named here, and confirm that the changed role files cover each case without weakening required records, gates, or ownership boundaries.

- R1 Manual-status helper ledger bullet: use [Dev-T43](../done/Dev-T43.md) run `harness/runs/Dev-T43-20261220-2332`, whose run log records an Orchestrator ledger bullet at 23:33:20, the helper bullet `ledger Dev-T43: to-do -> in-progress; Done on remains empty` at 23:33:22, the `Implementor dispatched pass 1` bullet at 23:33:30, and the correction at 23:35:59. Confirm the edited `manual-run.md` paragraph states that `manual-status` appends its own one current-time ledger bullet to `run.log` and updates the heartbeat, requires running it after readiness and decision checks and before the `Implementor dispatched pass N` bullet, forbids a separate ledger bullet for that transition when the helper writes it, and preserves the transition-authorization rule, helper behavior, and README command reference.
- R2 Declared learning-topic closeout deliverable: use [Dev-T44](../done/Dev-T44.md) run `harness/runs/Dev-T44-20261220-2224`, with `handoff-1.md`, `evaluation-1.md`, `closeout-checks.txt`, and `evidence/legacy-merge-nullable-destinations.baseline.md`. Confirm the new `manual-run.md` paragraph covers only a ticket with no implementation paths whose only deliverable is a ticket-declared Orchestrator-closeout-only `learnings/<topic>.md` path, and states the working-tree edit, formatting, check run and record, Implementor pass 1 no-op/resolved verification handoff with empty `changed-paths-1.txt`, baseline-to-working-tree diff to the Evaluator, and closeout-commit inclusion. Confirm the core Technical learnings exception names run-discovered candidates, does not cover that ticket-declared deliverable, and keeps the Implementor and Evaluator no-edit rule, scope gate, and allowance separation unchanged.
- R3 Split-contract agreement and unchanged limits: confirm the Orchestrator core and selected `manual-run.md` agree, and no core rule allows `manual-run.md` to conflict with, weaken, or override the core. Confirm only `harness/roles/procedures/orchestrator/manual-run.md` changes among selected Orchestrator procedures, and `harness/roles/procedures/orchestrator/tool-run.md`, `gate-exceptions.md`, `recovery.md`, `human-acceptance.md`, `blocking-child.md`, and `audit.md` are unchanged. Confirm `harness/README.md`, the runner, gates, wrappers, checks, templates, and the lightweight contract are unchanged, and preserve the preflight self-test phrases named under Mechanical checks.
- R4 Word targets and backlog: run `wc -w` on `harness/roles/orchestrator.md` and `harness/roles/procedures/orchestrator/tool-run.md`; confirm the core is at most 7,200 words and core plus `tool-run.md` is at most 8,500 words. Confirm item 3 in both backlog tables records the post-implementation values, the target values are unchanged, the Evaluator and Implementor measurements and owner decision are preserved, and unrelated backlog rows and sections are unchanged. Confirm tightening is meaning-preserving and no rule was dropped, weakened, or moved to meet a target.
- R5 Scope and preservation: confirm only the three execution profile paths change during implementation. Confirm lesson files are unchanged and `Dev-T44` Proposal 2 is not changed by this ticket. Confirm no change to other procedure files, role cores, the runner, `harness/gates/commit-scope.java`, wrappers, checks, templates, the lightweight contract, application code, API contracts, generated files, dependencies, or other tickets.

### Lesson provenance

- `harness/lessons/lesson-Dev-T43-20261220-2332.md`, Proposal 1: pending; not applied.
- `harness/lessons/lesson-Dev-T44-20261220-2224.md`, Proposal 1: pending; not applied. Proposal 2 is out of scope and is already implemented by [Agent-T97](../done/Agent-T97.md).

These two proposals are the only lesson sources for this ticket. No lesson file is edited or marked applied during implementation.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T94.md`
- `harness/tickets/done/Agent-T94.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/roles/orchestrator.md`
- `harness/roles/procedures/orchestrator/manual-run.md`
- `harness/token-usage-backlog.md`

All three paths are exact declarable paths in the current `harness/gates/commit-scope.java`. None is built in, and no ticket-assigned gate extension is requested. The selected Orchestrator procedure path whose rules this ticket changes is `harness/roles/procedures/orchestrator/manual-run.md`; it is listed in `Execution profile.paths` and here. No other selected procedure path changes.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- None; this ticket changes role-contract and backlog prose only and adds no executable behavior. No durable automated test asserts the new wording; a wording test would duplicate contract text without testing real runs. The Evaluator verifies the requirements and review scenarios by source inspection. Automation is inappropriate for this wording-only scope.
- Existing `java harness/gates/preflight.java --self-test` includes the `dispatch-guidance` fixtures that read `harness/roles/orchestrator.md` and require `java harness/gates/preflight.java <expected-branch>`, `java harness/gates/preflight.java --active-ticket <ticket-id> --expected-branch <ticket-id>`, `initial preflights, branch creation or switching, new runs, and continuations`, `after the Orchestrator has independently attributed pending state`, `does not prove authorship`, `unattributed or ambiguous state`, and `Ticket-assigned gate extensions`. Keep those phrases in `harness/roles/orchestrator.md` and keep this self-test passing.
- Existing `java harness/gates/commit-scope.java --self-test` validates the exact declarable implementation paths and existing gate behavior; no gate change is requested.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no application build or test checks are required; state that explicitly. Do not run backend or frontend application build or test commands for this ticket.
- Because the change touches `harness/roles/` and `harness/token-usage-backlog.md`, run from the repository root `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test`; both must exit 0.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure, including paragraph boundaries at named paragraphs.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="harness/roles/orchestrator.md harness/roles/procedures/orchestrator/manual-run.md harness/token-usage-backlog.md"` from the repository root, review the exact changed-file list, and run `git diff --check`.
- Bounded link resolution review: for each of the three changed Markdown files, confirm every relative link introduced or changed in that file resolves from that file's own directory. Do not run a repository-wide link check or add tooling.
- Measurement check: run `wc -w` on `harness/roles/orchestrator.md` and `harness/roles/procedures/orchestrator/tool-run.md`. Confirm the core and core-plus-`tool-run.md` values are within the recorded targets and match item 3 in both `Remaining original recommendations` and `Concrete gaps and safety conditions` in `harness/token-usage-backlog.md`. Confirm the target values are unchanged, the other role measurements and owner decision are preserved, and unrelated backlog rows and sections are unchanged.
- Text review: inspect the edited paragraph and new paragraph in `harness/roles/procedures/orchestrator/manual-run.md` and the edited Technical learnings paragraph in `harness/roles/orchestrator.md` against every requirement in this ticket. Confirm all details and limits are present, the core and selected procedure agree, `harness/README.md` is unchanged, and no rule is dropped, weakened, or moved to meet a word target.
- Scope-gate classification check: confirm each of the three implementation paths is an exact declarable path in the current `harness/gates/commit-scope.java` and none is built in. Confirm no gate, allowance input, or scope source changes.
- Changed-path review: run `git diff --name-only <baseline>..<implementation>` and confirm it contains only `harness/roles/orchestrator.md`, `harness/roles/procedures/orchestrator/manual-run.md`, and `harness/token-usage-backlog.md`. At closeout, the ticket move and ledger update add only `harness/plan.md`, `harness/tickets/Agent-T94.md`, and `harness/tickets/done/Agent-T94.md`. Confirm no other file changed.

## One-time manual verification

None. No human-only check is required; the Implementor and Evaluator perform the review scenarios as part of their normal handoff and evaluation.

## Acceptance criteria

- The `Dev-T43` Proposal 1 requirement is in the named `harness/roles/procedures/orchestrator/manual-run.md` paragraph: `manual-status` appends one current-time `ledger <ticket-id>: <previous> -> <next>; Done on remains empty` bullet to `run.log` and updates the heartbeat; the Orchestrator runs it after readiness and decision checks and before appending the `Implementor dispatched pass N` bullet; and it does not write a separate ledger bullet for that transition when the helper writes it. The transition-authorization rule, helper behavior, and README command reference are unchanged.
- The `Dev-T44` Proposal 1 requirement is in a new `harness/roles/procedures/orchestrator/manual-run.md` paragraph for a ticket with no implementation paths whose only deliverable is a ticket-declared Orchestrator-closeout-only `learnings/<topic>.md` path: after scope readiness and the decision gate the Orchestrator applies the exact ticket edit in the working tree, formats it, runs and records the ticket checks, dispatches Implementor pass 1 for the no-op/resolved verification handoff with an empty `changed-paths-1.txt`, gives the Evaluator the captured baseline-to-working-tree diff of that exact path as the candidate change, and includes the path in the closeout commit after a pass. The core Technical learnings paragraph has the matching exception sentence that names run-discovered candidates and does not cover this ticket-declared deliverable. The scope gate, the separation between implementation and closeout allowances, and the Implementor and Evaluator no-edit rule for tracked learnings are unchanged.
- The Orchestrator core and the selected `harness/roles/procedures/orchestrator/manual-run.md` procedure agree, and only that selected Orchestrator procedure changes. No selector trigger or summary changed. No other procedure, `harness/README.md`, runner, gate, wrapper, check, template, lightweight contract, application code, API contract, generated file, dependency, lesson file, or other ticket changed. `Dev-T44` Proposal 2 is out of scope and is not changed by this ticket.
- `wc -w harness/roles/orchestrator.md` is at most 7,200 words and `harness/roles/orchestrator.md` plus `harness/roles/procedures/orchestrator/tool-run.md` is at most 8,500 words after the additions. The targets are met by concise additions and meaning-preserving tightening; the target values are unchanged without owner approval; no rule is dropped, weakened, or moved to a procedure. If a target cannot be met without dropping an obligation or moving a shared rule, the handoff reports the measured count and exact blocking rules and the run stops for owner refinement; no target is exceeded silently or claimed as met.
- Item 3 in both `Remaining original recommendations` and `Concrete gaps and safety conditions` in `harness/token-usage-backlog.md` records the post-implementation Orchestrator core and core-plus-`tool-run.md` measurements, keeps the Evaluator and Implementor measurements, the owner decision, the pre-sizing safety condition, and the target values unchanged, and changes no other row or section. If the run stops for owner refinement, the backlog records the stop result rather than a false claim.
- Only the three execution profile paths change during implementation. At closeout, the ticket move and ledger update add only `harness/plan.md`, `harness/tickets/Agent-T94.md`, and `harness/tickets/done/Agent-T94.md`.
- The Implementor handoff and Evaluator verdict walk through review scenarios R1 through R5. Both gate self-tests exit 0, Prettier formatting leaves the exact three implementation files, every changed relative link resolves from its own directory, `git diff --check` reports no errors, the word-target measurement check passes or records the stop result, and changed-path review matches.
- For lesson-provenance work, each exact proposal association is reconciled only after an independent passing evaluation and current owning-document verification. Verify both ticket and owning-document links resolve, preserve tracked or unresolved status for failed, stopped, awaiting-human, partial, ambiguous, or unverified work, and make retries idempotent. The Orchestrator records any follow-up ticket link or verified owning-document evidence and disposition; the Implementor does not edit lesson files or mark proposals applied.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
